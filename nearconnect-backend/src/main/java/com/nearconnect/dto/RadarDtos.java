package com.nearconnect.dto;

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
            String roomCode
    ) {
    }

    public record RadarPeerDto(
            UUID userId,
            String displayName,
            String proximity,
            boolean connectionActiveOrPending
    ) {
    }

    public record RadarNearbyResponse(
            boolean discoverable,
            List<RadarPeerDto> users
    ) {
    }
}
