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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory ephemeral proximity radar supporting adjustable radius (100m - 5km)
 * or venue room codes. Coordinates live only in RAM for 90s and are never written to PostgreSQL.
 */
@Service
public class EphemeralRadarService {

    private static final int DEFAULT_RADIUS_METERS = 1000;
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
                notifyPeersInRange(removed);
            }
            return new RadarDtos.RadarNearbyResponse(false, List.of());
        }

        if (!UserService.isOnboardingComplete(user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ONBOARDING_REQUIRED", "Complete 18+ onboarding first");
        }

        String roomCode = normalizeRoomCode(request.roomCode());
        Double lat = null;
        Double lng = null;
        if (roomCode == null) {
            if (request.latitude() == null || request.longitude() == null) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "LOCATION_OR_ROOM_REQUIRED",
                        "Enable location or enter a room code to go discoverable"
                );
            }
            // Round to ~100m precision in RAM to avoid exact tracking
            lat = Math.round(request.latitude() * 1000.0) / 1000.0;
            lng = Math.round(request.longitude() * 1000.0) / 1000.0;
        }

        int radiusMeters = request.radiusMeters() == null
                ? DEFAULT_RADIUS_METERS
                : Math.max(100, Math.min(5000, request.radiusMeters()));
        String vibe = request.vibe() == null ? "" : request.vibe().trim();

        if (!user.isDiscoverable()) {
            user.setDiscoverable(true);
            userRepository.save(user);
        }

        EphemeralPresence presence = new EphemeralPresence(
                userId,
                user.getDisplayName(),
                vibe,
                roomCode,
                lat,
                lng,
                radiusMeters,
                Instant.now().plus(PRESENCE_TTL_SECONDS, ChronoUnit.SECONDS)
        );
        EphemeralPresence previous = activePresence.put(userId, presence);
        if (previous == null || !previous.sameSpot(presence)) {
            notifyPeersInRange(presence);
            if (previous != null) {
                notifyPeersInRange(previous);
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
            notifyPeersInRange(presence);
        }
    }

    private List<RadarDtos.RadarPeerDto> findNearbyPeers(UUID userId, EphemeralPresence self) {
        Instant now = Instant.now();
        Set<UUID> blockedPeers = blockRepository.findAllBlockedPeerIds(userId);
        Set<UUID> activeConnections = new HashSet<>(
                connectionRequestRepository.findPeerIdsWithPendingOrAccepted(userId)
        );

        record RankedPeer(double distanceMeters, RadarDtos.RadarPeerDto dto) {}
        List<RankedPeer> ranked = new ArrayList<>();

        for (EphemeralPresence candidate : activePresence.values()) {
            if (candidate.userId().equals(userId) || candidate.expiresAt().isBefore(now)) {
                continue;
            }
            if (blockedPeers.contains(candidate.userId())) {
                continue;
            }
            Double meters = matchDistanceMeters(self, candidate);
            if (meters != null) {
                String proximity = meters <= 200.0 ? "Near" : "Far";
                String label = formatDistanceLabel(self.roomCode() != null, meters);
                ranked.add(new RankedPeer(
                        meters,
                        new RadarDtos.RadarPeerDto(
                                candidate.userId(),
                                candidate.displayName(),
                                proximity,
                                label,
                                candidate.vibe(),
                                activeConnections.contains(candidate.userId())
                        )
                ));
            }
        }
        ranked.sort(Comparator.comparingDouble(RankedPeer::distanceMeters));
        return ranked.stream().map(RankedPeer::dto).toList();
    }

    private void notifyPeersInRange(EphemeralPresence source) {
        Instant now = Instant.now();
        List<UUID> targets = new ArrayList<>();
        for (EphemeralPresence candidate : activePresence.values()) {
            if (candidate.userId().equals(source.userId()) || candidate.expiresAt().isBefore(now)) {
                continue;
            }
            if (matchDistanceMeters(source, candidate) != null) {
                targets.add(candidate.userId());
            }
        }
        if (!targets.isEmpty()) {
            realtimeService.broadcastToUsers(targets, "RADAR_UPDATED", Map.of("reason", "presence_change"));
        }
    }

    private static Double matchDistanceMeters(EphemeralPresence a, EphemeralPresence b) {
        if (a.roomCode() != null && b.roomCode() != null) {
            return a.roomCode().equals(b.roomCode()) ? 0.0 : null;
        }
        if (a.lat() != null && a.lng() != null && b.lat() != null && b.lng() != null) {
            double meters = haversineMeters(a.lat(), a.lng(), b.lat(), b.lng());
            int effectiveRadius = Math.min(a.radiusMeters(), b.radiusMeters());
            return meters <= effectiveRadius ? meters : null;
        }
        return null;
    }

    private static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        final double earthRadiusMeters = 6_371_000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double sinLat = Math.sin(dLat / 2);
        double sinLon = Math.sin(dLon / 2);
        double a = sinLat * sinLat
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * sinLon * sinLon;
        return 2 * earthRadiusMeters * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static String formatDistanceLabel(boolean sameRoom, double meters) {
        if (sameRoom) return "Same venue";
        if (meters < 150) return "< 150 m away";
        if (meters < 1000) return "~" + (Math.round(meters / 100.0) * 100) + " m away";
        return String.format(Locale.US, "~%.1f km away", meters / 1000.0);
    }

    private static String normalizeRoomCode(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record EphemeralPresence(
            UUID userId,
            String displayName,
            String vibe,
            String roomCode,
            Double lat,
            Double lng,
            int radiusMeters,
            Instant expiresAt
    ) {
        boolean sameSpot(EphemeralPresence other) {
            return java.util.Objects.equals(roomCode, other.roomCode)
                    && java.util.Objects.equals(lat, other.lat)
                    && java.util.Objects.equals(lng, other.lng)
                    && radiusMeters == other.radiusMeters
                    && java.util.Objects.equals(vibe, other.vibe);
        }
    }
}
