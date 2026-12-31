package com.nearconnect.service;

import com.nearconnect.config.AppProperties;
import com.nearconnect.domain.BleEphemeralTokenEntity;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.dto.DiscoveryDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.BleEphemeralTokenRepository;
import com.nearconnect.repository.ConnectionRequestRepository;
import com.nearconnect.repository.UserBlockRepository;
import com.nearconnect.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class DiscoveryService {

    private static final Pattern HEX_12_PATTERN = Pattern.compile("^[0-9a-f]{12}$");

    private final SecureRandom secureRandom = new SecureRandom();
    private final UserService userService;
    private final UserRepository userRepository;
    private final BleEphemeralTokenRepository tokenRepository;
    private final UserBlockRepository blockRepository;
    private final ConnectionRequestRepository connectionRequestRepository;
    private final AppProperties properties;

    public DiscoveryService(
            UserService userService,
            UserRepository userRepository,
            BleEphemeralTokenRepository tokenRepository,
            UserBlockRepository blockRepository,
            ConnectionRequestRepository connectionRequestRepository,
            AppProperties properties
    ) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.blockRepository = blockRepository;
        this.connectionRequestRepository = connectionRequestRepository;
        this.properties = properties;
    }

    @Transactional
    public DiscoveryDtos.DiscoveryTokenResponse setDiscoverable(UUID userId, boolean discoverable) {
        UserEntity user = userService.getRequiredUser(userId);
        if (discoverable && !UserService.isOnboardingComplete(user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ONBOARDING_REQUIRED", "Complete 18+ onboarding first");
        }

        user.setDiscoverable(discoverable);
        userRepository.save(user);

        if (!discoverable) {
            tokenRepository.deleteByUserId(userId);
            return new DiscoveryDtos.DiscoveryTokenResponse(false, null, null);
        }

        BleEphemeralTokenEntity token = getOrCreateCurrentToken(user);
        return new DiscoveryDtos.DiscoveryTokenResponse(true, token.getTokenHex(), token.getExpiresAt());
    }

    @Transactional
    public DiscoveryDtos.DiscoveryTokenResponse getActiveToken(UUID userId) {
        UserEntity user = userService.getRequiredUser(userId);
        if (!user.isDiscoverable()) {
            return new DiscoveryDtos.DiscoveryTokenResponse(false, null, null);
        }
        BleEphemeralTokenEntity token = getOrCreateCurrentToken(user);
        return new DiscoveryDtos.DiscoveryTokenResponse(true, token.getTokenHex(), token.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public DiscoveryDtos.ResolveNearbyResponse resolveNearby(UUID requesterId, List<String> rawTokenHexes) {
        UserEntity requester = userService.getRequiredUser(requesterId);
        if (!UserService.isOnboardingComplete(requester)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ONBOARDING_REQUIRED", "Complete 18+ onboarding first");
        }
        if (rawTokenHexes == null || rawTokenHexes.isEmpty()) {
            return new DiscoveryDtos.ResolveNearbyResponse(List.of());
        }

        List<String> validHexes = rawTokenHexes.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> HEX_12_PATTERN.matcher(s).matches())
                .distinct()
                .toList();

        if (validHexes.isEmpty()) {
            return new DiscoveryDtos.ResolveNearbyResponse(List.of());
        }

        Instant graceCutoff = Instant.now().minus(properties.discovery().tokenGraceMinutes(), ChronoUnit.MINUTES);
        List<BleEphemeralTokenEntity> matches = tokenRepository.findActiveTokens(validHexes, graceCutoff);

        Set<UUID> blockedPeerIds = blockRepository.findAllBlockedPeerIds(requesterId);
        Set<UUID> activeConnectionPeers = new HashSet<>(
                connectionRequestRepository.findPeerIdsWithPendingOrAccepted(requesterId)
        );

        // Keep newest token per nearby user if a rotation just happened within the grace window
        Map<UUID, BleEphemeralTokenEntity> latestByUser = new HashMap<>();
        for (BleEphemeralTokenEntity token : matches) {
            UUID targetUserId = token.getUser().getId();
            if (targetUserId.equals(requesterId) || blockedPeerIds.contains(targetUserId)) {
                continue;
            }
            latestByUser.merge(targetUserId, token, (existing, candidate) ->
                    candidate.getIssuedAt().isAfter(existing.getIssuedAt()) ? candidate : existing
            );
        }

        List<DiscoveryDtos.NearbyUserDto> result = new ArrayList<>();
        for (BleEphemeralTokenEntity token : latestByUser.values()) {
            UserEntity peer = token.getUser();
            result.add(new DiscoveryDtos.NearbyUserDto(
                    token.getTokenHex(),
                    peer.getId(),
                    peer.getDisplayName(),
                    activeConnectionPeers.contains(peer.getId())
            ));
        }
        return new DiscoveryDtos.ResolveNearbyResponse(result);
    }

    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void purgeExpiredTokens() {
        Instant cutoff = Instant.now().minus(properties.discovery().tokenGraceMinutes() + 5, ChronoUnit.MINUTES);
        tokenRepository.deleteExpiredBefore(cutoff);
    }

    private BleEphemeralTokenEntity getOrCreateCurrentToken(UserEntity user) {
        Instant now = Instant.now();
        // Rotate slightly early if less than 1 minute remains on current token
        Instant minValidUntil = now.plus(1, ChronoUnit.MINUTES);
        return tokenRepository.findTopByUserIdAndExpiresAtAfterOrderByIssuedAtDesc(user.getId(), minValidUntil)
                .orElseGet(() -> issueNewToken(user, now));
    }

    private BleEphemeralTokenEntity issueNewToken(UserEntity user, Instant now) {
        // 6 bytes (12 hex chars) fits in a 31-byte legacy BLE packet alongside a 128-bit Service UUID
        byte[] randomBytes = new byte[6];
        secureRandom.nextBytes(randomBytes);
        String tokenHex = HexFormat.of().formatHex(randomBytes);

        BleEphemeralTokenEntity entity = new BleEphemeralTokenEntity();
        entity.setUser(user);
        entity.setTokenHex(tokenHex);
        entity.setIssuedAt(now);
        entity.setExpiresAt(now.plus(properties.discovery().tokenTtlMinutes(), ChronoUnit.MINUTES));
        return tokenRepository.save(entity);
    }
}
