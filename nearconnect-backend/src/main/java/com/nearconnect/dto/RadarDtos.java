package com.nearconnect.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class RadarDtos {

    private RadarDtos() {
    }

    public record RadarHeartbeatRequest(
            boolean discoverable,
            Double latitude,
            Double longitude,
            @Size(max = 24, message = "Room code must be at most 24 characters")
            String roomCode,
            @Min(100)
            @Max(5000)
            Integer radiusMeters,
            @Size(max = 80, message = "Vibe must be at most 80 characters")
            String vibe
    ) {
    }

    public record RadarPeerDto(
            UUID userId,
            String displayName,
            String proximity,
            String distanceLabel,
            String vibe,
            boolean connectionActiveOrPending
    ) {
    }

    public record RadarNearbyResponse(
            boolean discoverable,
            List<RadarPeerDto> users
    ) {
    }
}
