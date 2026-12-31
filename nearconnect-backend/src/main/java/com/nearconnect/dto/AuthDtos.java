package com.nearconnect.dto;

import jakarta.validation.constraints.NotBlank;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record GoogleAuthRequest(
            @NotBlank(message = "Google ID token is required")
            String idToken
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
