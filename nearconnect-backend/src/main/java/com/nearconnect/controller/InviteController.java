package com.nearconnect.controller;

import com.nearconnect.dto.InviteDtos;
import com.nearconnect.security.AuthenticatedUser;
import com.nearconnect.service.InviteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invites")
public class InviteController {

    private final InviteService inviteService;

    public InviteController(InviteService inviteService) {
        this.inviteService = inviteService;
    }

    @PostMapping
    public InviteDtos.CreateInviteResponse createInvite(@AuthenticationPrincipal AuthenticatedUser user) {
        return inviteService.createInvite(user.userId());
    }

    @GetMapping("/public/{token}")
    public InviteDtos.PublicInviteInfoResponse getPublicInvite(@PathVariable String token) {
        return inviteService.getPublicInvite(token);
    }

    @PostMapping("/public/{token}/accept")
    public InviteDtos.AcceptInviteResponse acceptInvite(
            @PathVariable String token,
            @Valid @RequestBody InviteDtos.AcceptInviteRequest request
    ) {
        return inviteService.acceptInvite(token, request);
    }

    @PostMapping("/public/{token}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void declineInvite(@PathVariable String token) {
        inviteService.declineInvite(token);
    }
}
