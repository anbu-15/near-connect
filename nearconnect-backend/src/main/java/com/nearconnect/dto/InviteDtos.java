package com.nearconnect.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class InviteDtos {

    private InviteDtos() {
    }

    public record CreateInviteResponse(
            String inviteToken,
            String sharePath,
            Instant expiresAt
    ) {
    }

    public record PublicInviteInfoResponse(
            String inviterDisplayName,
            String status,
            Instant expiresAt
    ) {
    }

    public record AcceptInviteRequest(
            @AssertTrue(message = "You must confirm you are 18 or older")
            boolean adultConfirmed,
            @NotBlank(message = "Display name is required")
            @Size(min = 2, max = 40, message = "Display name must be 2 to 40 characters")
            String displayName,
            @NotBlank(message = "Instagram username is required")
            @Pattern(
                    regexp = "^[a-zA-Z0-9._]{1,30}$",
                    message = "Enter a valid Instagram username without @"
            )
            String instagramUsername
    ) {
    }

    public record AcceptInviteResponse(
            String inviterDisplayName,
            String inviterInstagramUsername
    ) {
    }
}
