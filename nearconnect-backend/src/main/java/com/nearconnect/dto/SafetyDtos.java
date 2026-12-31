package com.nearconnect.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SafetyDtos {

    private SafetyDtos() {
    }

    public record ReportUserRequest(
            @NotNull(message = "reportedUserId is required")
            UUID reportedUserId,
            @NotBlank(message = "reason is required")
            @Size(max = 50, message = "reason must be at most 50 characters")
            String reason,
            @Size(max = 500, message = "details must be at most 500 characters")
            String details
    ) {
    }

    public record BlockedUserDto(
            UUID userId,
            String displayName,
            Instant blockedAt
    ) {
    }

    public record BlockedUsersResponse(
            List<BlockedUserDto> blockedUsers
    ) {
    }
}
