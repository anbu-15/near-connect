package com.nearconnect.controller;

import com.nearconnect.dto.SafetyDtos;
import com.nearconnect.security.AuthenticatedUser;
import com.nearconnect.service.SafetyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/safety")
public class SafetyController {

    private final SafetyService safetyService;

    public SafetyController(SafetyService safetyService) {
        this.safetyService = safetyService;
    }

    @PostMapping("/block/{targetUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void blockUser(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID targetUserId
    ) {
        safetyService.blockUser(user.userId(), targetUserId);
    }

    @DeleteMapping("/block/{targetUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblockUser(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID targetUserId
    ) {
        safetyService.unblockUser(user.userId(), targetUserId);
    }

    @GetMapping("/blocks")
    public SafetyDtos.BlockedUsersResponse getBlockedUsers(@AuthenticationPrincipal AuthenticatedUser user) {
        return safetyService.getBlockedUsers(user.userId());
    }

    @PostMapping("/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reportUser(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody SafetyDtos.ReportUserRequest request
    ) {
        safetyService.reportUser(user.userId(), request);
    }
}
