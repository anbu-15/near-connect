package com.nearconnect.controller;

import com.nearconnect.dto.AuthDtos;
import com.nearconnect.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/google")
    public AuthDtos.AuthResponse googleSignIn(@Valid @RequestBody AuthDtos.GoogleAuthRequest request) {
        return authService.authenticateWithGoogle(request.idToken());
    }

    @PostMapping("/guest")
    public AuthDtos.AuthResponse guestSignIn(@Valid @RequestBody AuthDtos.GuestAuthRequest request) {
        return authService.authenticateAsGuest(request.deviceKey());
    }

    @PostMapping("/refresh")
    public AuthDtos.AuthResponse refresh(@Valid @RequestBody AuthDtos.RefreshTokenRequest request) {
        return authService.refresh(request.refreshToken());
    }
}
