package com.nearconnect.service;

import com.nearconnect.domain.UserEntity;
import com.nearconnect.dto.RadarDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.ConnectionRequestRepository;
import com.nearconnect.repository.UserBlockRepository;
import com.nearconnect.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory ephemeral proximity radar (~150m grid cells or venue room codes).
 * Raw coordinates are never stored in memory or written to PostgreSQL.
 */
@Service
public class EphemeralRadarService {

    private static final double GRID_SCALE = 700.0; // ~150m latitude/longitude bucket
    private static final long PRESENCE_TTL_SECONDS = 90;

    private final Map<UUID, EphemeralPresence> activePresence = new ConcurrentHashMap<>();
    private final UserService userService;
    private final UserRepository userRepository;
    private final UserBlockRepository blockRepository;
    private final ConnectionRequestRepository connectionRequestRepository;
    private final RealtimeEventService realtimeService;

    public EphemeralRadarService(
            UserService userService,
            UserRepository userRepository,
            UserBlockRepository blockRepository,
            ConnectionRequestRepository connectionRequestRepository,
            RealtimeEventService realtimeService
    ) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.blockRepository = blockRepository;
        this.connectionRequestRepository = connectionRequestRepository;
        this.realtimeService = realtimeService;
    }

    @Transactional
    public RadarDtos.RadarNearbyResponse heartbeat(UUID userId, RadarDtos.RadarHeartbeatRequest request) {
        UserEntity user = userService.getRequiredUser(userId);
        if (!request.discoverable()) {
            EphemeralPresence removed = activePresence.remove(userId);
            if (user.isDiscoverable()) {
                user.setDiscoverable(false);
                userRepository.save(user);
            }
            if (removed != null) {
                notifyPeersInBucket(removed);
            }
            return new RadarDtos.RadarNearbyResponse(false, List.of());
        }

        if (!UserService.isOnboardingComplete(user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ONBOARDING_REQUIRED", "Complete 18+ onboarding first");
        }

        String roomCode = normalizeRoomCode(request.roomCode());
        Integer gx = null;
        Integer gy = null;
        if (roomCode == null) {
            if (request.latitude() == null || request.longitude() == null) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "LOCATION_OR_ROOM_REQUIRED",
                        "Enable location or enter a room code to go discoverable"
                );
            }
            gx = (int) Math.round(request.latitude() * GRID_SCALE);
            gy = (int) Math.round(request.longitude() * GRID_SCALE);
        }

        if (!user.isDiscoverable()) {
            user.setDiscoverable(true);
            userRepository.save(user);
        }

        EphemeralPresence presence = new EphemeralPresence(
                userId,
                user.getDisplayName(),
                roomCode,
                gx,
                gy,
                Instant.now().plus(PRESENCE_TTL_SECONDS, ChronoUnit.SECONDS)
        );
        EphemeralPresence previous = activePresence.put(userId, presence);
        if (previous == null || !previous.sameBucket(presence)) {
            notifyPeersInBucket(presence);
            if (previous != null) {
                notifyPeersInBucket(previous);
            }
        }

        return new RadarDtos.RadarNearbyResponse(true, findNearbyPeers(userId, presence));
    }

    @Transactional(readOnly = true)
    public RadarDtos.RadarNearbyResponse getNearby(UUID userId) {
        EphemeralPresence self = activePresence.get(userId);
        if (self == null || self.expiresAt().isBefore(Instant.now())) {
            return new RadarDtos.RadarNearbyResponse(false, List.of());
        }
        return new RadarDtos.RadarNearbyResponse(true, findNearbyPeers(userId, self));
    }

    @Scheduled(fixedDelay = 30_000)
    public void purgeExpiredPresence() {
        Instant now = Instant.now();
        List<EphemeralPresence> removed = new ArrayList<>();
        activePresence.entrySet().removeIf(entry -> {
            if (entry.getValue().expiresAt().isBefore(now)) {
                removed.add(entry.getValue());
                return true;
            }
            return false;
        });
        for (EphemeralPresence presence : removed) {
            notifyPeersInBucket(presence);
        }
    }

    private List<RadarDtos.RadarPeerDto> findNearbyPeers(UUID userId, EphemeralPresence self) {
        Instant now = Instant.now();
        Set<UUID> blockedPeers = blockRepository.findAllBlockedPeerIds(userId);
        Set<UUID> activeConnections = new HashSet<>(
                connectionRequestRepository.findPeerIdsWithPendingOrAccepted(userId)
        );

        List<RadarDtos.RadarPeerDto> peers = new ArrayList<>();
        for (EphemeralPresence candidate : activePresence.values()) {
            if (candidate.userId().equals(userId) || candidate.expiresAt().isBefore(now)) {
                continue;
            }
            if (blockedPeers.contains(candidate.userId())) {
                continue;
            }
            String proximity = computeProximity(self, candidate);
            if (proximity != null) {
                peers.add(new RadarDtos.RadarPeerDto(
                        candidate.userId(),
                        candidate.displayName(),
                        proximity,
                        activeConnections.contains(candidate.userId())
                ));
            }
        }
        return peers;
    }

    private void notifyPeersInBucket(EphemeralPresence source) {
        Instant now = Instant.now();
        List<UUID> targets = new ArrayList<>();
        for (EphemeralPresence candidate : activePresence.values()) {
            if (candidate.userId().equals(source.userId()) || candidate.expiresAt().isBefore(now)) {
                continue;
            }
            if (computeProximity(source, candidate) != null) {
                targets.add(candidate.userId());
            }
        }
        if (!targets.isEmpty()) {
            realtimeService.broadcastToUsers(targets, "RADAR_UPDATED", Map.of("reason", "presence_change"));
        }
    }

    private static String computeProximity(EphemeralPresence a, EphemeralPresence b) {
        if (a.roomCode() != null && b.roomCode() != null) {
            return a.roomCode().equals(b.roomCode()) ? "Near" : null;
        }
        if (a.gx() != null && a.gy() != null && b.gx() != null && b.gy() != null) {
            int dx = Math.abs(a.gx() - b.gx());
            int dy = Math.abs(a.gy() - b.gy());
            if (dx == 0 && dy == 0) {
                return "Near";
            }
            if (dx <= 1 && dy <= 1) {
                return "Far";
            }
        }
        return null;
    }

    private static String normalizeRoomCode(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record EphemeralPresence(
            UUID userId,
            String displayName,
            String roomCode,
            Integer gx,
            Integer gy,
            Instant expiresAt
    ) {
        boolean sameBucket(EphemeralPresence other) {
            return java.util.Objects.equals(roomCode, other.roomCode)
                    && java.util.Objects.equals(gx, other.gx)
                    && java.util.Objects.equals(gy, other.gy);
        }
    }
}
