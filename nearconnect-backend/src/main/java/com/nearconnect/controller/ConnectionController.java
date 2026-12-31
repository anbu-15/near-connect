package com.nearconnect.controller;

import com.nearconnect.dto.ConnectionDtos;
import com.nearconnect.security.AuthenticatedUser;
import com.nearconnect.service.ConnectionService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/connections")
public class ConnectionController {

    private final ConnectionService connectionService;

    public ConnectionController(ConnectionService connectionService) {
        this.connectionService = connectionService;
    }

    @PostMapping("/request")
    public ConnectionDtos.ConnectionRequestResponse sendRequest(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ConnectionDtos.SendConnectionRequest request
    ) {
        return connectionService.sendRequest(user.userId(), request.targetUserId());
    }

    @PostMapping("/{requestId}/respond")
    public ConnectionDtos.ConnectionRequestResponse respond(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID requestId,
            @Valid @RequestBody ConnectionDtos.RespondConnectionRequest request
    ) {
        return connectionService.respond(user.userId(), requestId, request.action());
    }

    @GetMapping("/requests/incoming")
    public ConnectionDtos.IncomingRequestsResponse incomingRequests(@AuthenticationPrincipal AuthenticatedUser user) {
        return connectionService.getIncomingRequests(user.userId());
    }

    @GetMapping("/matches")
    public ConnectionDtos.MatchesResponse matches(@AuthenticationPrincipal AuthenticatedUser user) {
        return connectionService.getMatches(user.userId());
    }
}
