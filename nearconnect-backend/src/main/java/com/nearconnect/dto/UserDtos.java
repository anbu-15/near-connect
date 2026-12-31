package com.nearconnect.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class UserDtos {

    private UserDtos() {
    }

    public record OnboardingRequest(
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

    public record UpdateProfileRequest(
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

    public record RegisterFcmTokenRequest(
            @NotBlank(message = "FCM token is required")
            String fcmToken,
            @NotBlank(message = "Platform is required")
            @Pattern(regexp = "^(ANDROID|IOS)$", message = "Platform must be ANDROID or IOS")
            String platform
    ) {
    }

    public record UserProfileResponse(
            UUID id,
            String displayName,
            String instagramUsername,
            boolean adultConfirmed,
            boolean onboardingComplete,
            boolean discoverable
    ) {
    }
}
