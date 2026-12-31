package com.nearconnect.controller;

import com.nearconnect.dto.RadarDtos;
import com.nearconnect.security.AuthenticatedUser;
import com.nearconnect.service.EphemeralRadarService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/radar")
public class RadarController {

    private final EphemeralRadarService radarService;

    public RadarController(EphemeralRadarService radarService) {
        this.radarService = radarService;
    }

    @PostMapping("/heartbeat")
    public RadarDtos.RadarNearbyResponse heartbeat(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody RadarDtos.RadarHeartbeatRequest request
    ) {
        return radarService.heartbeat(user.userId(), request);
    }

    @GetMapping("/nearby")
    public RadarDtos.RadarNearbyResponse nearby(@AuthenticationPrincipal AuthenticatedUser user) {
        return radarService.getNearby(user.userId());
    }
}
