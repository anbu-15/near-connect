package com.nearconnect.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class DiscoveryDtos {

    private DiscoveryDtos() {
    }

    public record UpdateDiscoveryStatusRequest(
            boolean discoverable
    ) {
    }

    public record DiscoveryTokenResponse(
            boolean discoverable,
            String tokenHex,
            Instant expiresAt
    ) {
    }

    public record ResolveNearbyRequest(
            @NotNull(message = "tokenHexes list is required")
            @Size(max = 50, message = "Cannot resolve more than 50 tokens at once")
            List<String> tokenHexes
    ) {
    }

    public record NearbyUserDto(
            String tokenHex,
            UUID userId,
            String displayName,
            boolean connectionActiveOrPending
    ) {
    }

    public record ResolveNearbyResponse(
            List<NearbyUserDto> users
    ) {
    }
}
