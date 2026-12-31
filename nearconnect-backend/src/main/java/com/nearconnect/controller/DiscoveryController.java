package com.nearconnect.controller;

import com.nearconnect.dto.DiscoveryDtos;
import com.nearconnect.security.AuthenticatedUser;
import com.nearconnect.service.DiscoveryService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DiscoveryController {

    private final DiscoveryService discoveryService;

    public DiscoveryController(DiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @PatchMapping("/discovery/status")
    public DiscoveryDtos.DiscoveryTokenResponse updateStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody DiscoveryDtos.UpdateDiscoveryStatusRequest request
    ) {
        return discoveryService.setDiscoverable(user.userId(), request.discoverable());
    }

    @GetMapping("/discovery/token")
    public DiscoveryDtos.DiscoveryTokenResponse getActiveToken(@AuthenticationPrincipal AuthenticatedUser user) {
        return discoveryService.getActiveToken(user.userId());
    }

    @PostMapping("/nearby/resolve")
    public DiscoveryDtos.ResolveNearbyResponse resolveNearby(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody DiscoveryDtos.ResolveNearbyRequest request
    ) {
        return discoveryService.resolveNearby(user.userId(), request.tokenHexes());
    }
}
