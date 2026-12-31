package com.nearconnect.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ConnectionDtos {

    private ConnectionDtos() {
    }

    public enum ConnectionAction {
        ACCEPT,
        DECLINE
    }

    public record SendConnectionRequest(
            @NotNull(message = "targetUserId is required")
            UUID targetUserId
    ) {
    }

    public record RespondConnectionRequest(
            @NotNull(message = "action is required")
            ConnectionAction action
    ) {
    }

    public record ConnectionRequestResponse(
            UUID requestId,
            String status,
            Instant createdAt
    ) {
    }

    public record IncomingRequestDto(
            UUID requestId,
            UUID senderUserId,
            String senderDisplayName,
            Instant createdAt
    ) {
    }

    public record IncomingRequestsResponse(
            List<IncomingRequestDto> requests
    ) {
    }

    public record MatchedUserDto(
            UUID requestId,
            UUID userId,
            String displayName,
            String instagramUsername,
            Instant connectedAt
    ) {
    }

    public record MatchesResponse(
            List<MatchedUserDto> matches
    ) {
    }
}
