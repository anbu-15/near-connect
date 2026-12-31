package com.nearconnect.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record GoogleAuthRequest(
            @NotBlank(message = "Google ID token is required")
            String idToken
    ) {
    }

    public record GuestAuthRequest(
            @NotBlank(message = "Device key is required")
            @Size(min = 16, max = 100, message = "Device key must be 16 to 100 characters")
            String deviceKey
    ) {
    }

    public record RefreshTokenRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken
    ) {
    }

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            UserDtos.UserProfileResponse user
    ) {
    }
}
