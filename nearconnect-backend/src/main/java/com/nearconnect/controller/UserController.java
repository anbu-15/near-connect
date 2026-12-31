package com.nearconnect.controller;

import com.nearconnect.dto.UserDtos;
import com.nearconnect.security.AuthenticatedUser;
import com.nearconnect.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public UserDtos.UserProfileResponse getMe(@AuthenticationPrincipal AuthenticatedUser user) {
        return userService.getProfile(user.userId());
    }

    @PutMapping("/onboarding")
    public UserDtos.UserProfileResponse onboarding(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UserDtos.OnboardingRequest request
    ) {
        return userService.completeOnboarding(user.userId(), request);
    }

    @PatchMapping("/profile")
    public UserDtos.UserProfileResponse updateProfile(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UserDtos.UpdateProfileRequest request
    ) {
        return userService.updateProfile(user.userId(), request);
    }

    @PutMapping("/fcm-token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerFcmToken(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UserDtos.RegisterFcmTokenRequest request
    ) {
        userService.registerFcmToken(user.userId(), request);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@AuthenticationPrincipal AuthenticatedUser user) {
        userService.deleteAccount(user.userId());
    }
}
