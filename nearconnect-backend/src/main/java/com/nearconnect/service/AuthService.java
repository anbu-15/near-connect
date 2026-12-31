package com.nearconnect.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.dto.AuthDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.UserRepository;
import com.nearconnect.security.GoogleTokenVerifierService;
import com.nearconnect.security.JwtService;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuthService {

    private final GoogleTokenVerifierService googleVerifier;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    public AuthService(
            GoogleTokenVerifierService googleVerifier,
            UserRepository userRepository,
            JwtService jwtService
    ) {
        this.googleVerifier = googleVerifier;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthDtos.AuthResponse authenticateWithGoogle(String idToken) {
        GoogleIdToken.Payload payload = googleVerifier.verify(idToken);
        String googleSub = payload.getSubject();
        if (googleSub == null || googleSub.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_GOOGLE_SUB", "Missing Google account subject");
        }

        UserEntity user = userRepository.findByGoogleSub(googleSub)
                .orElseGet(() -> createNewUser(googleSub));

        return issueTokens(user);
    }

    @Transactional
    public AuthDtos.AuthResponse authenticateAsGuest(String deviceKey) {
        String subject = "guest:" + deviceKey.trim();
        UserEntity user = userRepository.findByGoogleSub(subject)
                .orElseGet(() -> createNewUser(subject));
        return issueTokens(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthResponse refresh(String refreshToken) {
        UUID userId;
        try {
            userId = jwtService.parseRefreshToken(refreshToken);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Invalid or expired refresh token");
        }

        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_DELETED", "Account no longer exists"));
        return issueTokens(user);
    }

    private UserEntity createNewUser(String googleSub) {
        UserEntity user = new UserEntity();
        user.setGoogleSub(googleSub);
        user.setDisplayName("");
        user.setInstagramUsername("");
        user.setAdultConfirmed(false);
        user.setDiscoverable(false);
        return userRepository.save(user);
    }

    private AuthDtos.AuthResponse issueTokens(UserEntity user) {
        return new AuthDtos.AuthResponse(
                jwtService.createAccessToken(user.getId()),
                jwtService.createRefreshToken(user.getId()),
                UserService.toProfileResponse(user)
        );
    }
}
