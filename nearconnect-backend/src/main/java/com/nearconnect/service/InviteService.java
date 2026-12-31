package com.nearconnect.service;

import com.nearconnect.config.AppProperties;
import com.nearconnect.domain.ConnectionRequestEntity;
import com.nearconnect.domain.ConnectionStatus;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.domain.WebInviteEntity;
import com.nearconnect.dto.InviteDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.ConnectionRequestRepository;
import com.nearconnect.repository.UserRepository;
import com.nearconnect.repository.WebInviteRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

@Service
public class InviteService {

    private final SecureRandom secureRandom = new SecureRandom();
    private final UserService userService;
    private final UserRepository userRepository;
    private final WebInviteRepository inviteRepository;
    private final ConnectionRequestRepository connectionRequestRepository;
    private final PushNotificationService pushService;
    private final AppProperties properties;

    public InviteService(
            UserService userService,
            UserRepository userRepository,
            WebInviteRepository inviteRepository,
            ConnectionRequestRepository connectionRequestRepository,
            PushNotificationService pushService,
            AppProperties properties
    ) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.inviteRepository = inviteRepository;
        this.connectionRequestRepository = connectionRequestRepository;
        this.pushService = pushService;
        this.properties = properties;
    }

    @Transactional
    public InviteDtos.CreateInviteResponse createInvite(UUID inviterId) {
        UserEntity inviter = userService.getRequiredUser(inviterId);
        if (!UserService.isOnboardingComplete(inviter)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ONBOARDING_REQUIRED", "Complete 18+ onboarding first");
        }

        Instant oneHourAgo = Instant.now().minus(1, ChronoUnit.HOURS);
        long recentInvites = inviteRepository.countByInviterIdAndCreatedAtAfter(inviterId, oneHourAgo);
        if (recentInvites >= properties.safety().maxRequestsPerHour()) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMIT_EXCEEDED",
                    "Hourly invite limit reached. Please try again later."
            );
        }

        byte[] bytes = new byte[18];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        Instant expiresAt = Instant.now().plus(properties.discovery().tokenTtlMinutes(), ChronoUnit.MINUTES);
        WebInviteEntity invite = new WebInviteEntity();
        invite.setInviter(inviter);
        invite.setInviteToken(token);
        invite.setStatus(ConnectionStatus.PENDING);
        invite.setExpiresAt(expiresAt);
        inviteRepository.save(invite);

        return new InviteDtos.CreateInviteResponse(token, "/c/" + token, expiresAt);
    }

    @Transactional(readOnly = true)
    public InviteDtos.PublicInviteInfoResponse getPublicInvite(String token) {
        WebInviteEntity invite = getRequiredInvite(token);
        String effectiveStatus = isExpired(invite) && invite.getStatus() == ConnectionStatus.PENDING
                ? "EXPIRED"
                : invite.getStatus().name();
        return new InviteDtos.PublicInviteInfoResponse(
                invite.getInviter().getDisplayName(),
                effectiveStatus,
                invite.getExpiresAt()
        );
    }

    @Transactional
    public InviteDtos.AcceptInviteResponse acceptInvite(String token, InviteDtos.AcceptInviteRequest request) {
        WebInviteEntity invite = getRequiredInvite(token);
        if (invite.getStatus() != ConnectionStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "INVITE_USED", "This invite has already been used.");
        }
        if (isExpired(invite)) {
            throw new ApiException(HttpStatus.GONE, "INVITE_EXPIRED", "This invite has expired.");
        }

        Instant now = Instant.now();
        UserEntity responder = new UserEntity();
        responder.setGoogleSub("web:" + UUID.randomUUID());
        responder.setDisplayName(request.displayName().trim());
        responder.setInstagramUsername(request.instagramUsername().trim().toLowerCase(Locale.ROOT));
        responder.setAdultConfirmed(true);
        responder.setAdultConfirmedAt(now);
        responder.setDiscoverable(false);
        UserEntity savedResponder = userRepository.save(responder);

        ConnectionRequestEntity connection = new ConnectionRequestEntity();
        connection.setSender(invite.getInviter());
        connection.setReceiver(savedResponder);
        connection.setStatus(ConnectionStatus.ACCEPTED);
        connection.setRespondedAt(now);
        ConnectionRequestEntity savedConnection = connectionRequestRepository.save(connection);

        invite.setStatus(ConnectionStatus.ACCEPTED);
        invite.setRespondedAt(now);
        inviteRepository.save(invite);

        pushService.sendConnectionAcceptedNotification(
                savedConnection.getId(),
                savedResponder,
                invite.getInviter()
        );

        return new InviteDtos.AcceptInviteResponse(
                invite.getInviter().getDisplayName(),
                invite.getInviter().getInstagramUsername()
        );
    }

    @Transactional
    public void declineInvite(String token) {
        WebInviteEntity invite = getRequiredInvite(token);
        if (invite.getStatus() == ConnectionStatus.PENDING && !isExpired(invite)) {
            invite.setStatus(ConnectionStatus.DECLINED);
            invite.setRespondedAt(Instant.now());
            inviteRepository.save(invite);
        }
    }

    private WebInviteEntity getRequiredInvite(String token) {
        return inviteRepository.findByInviteTokenWithInviter(token)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVITE_NOT_FOUND", "Invite link not found"));
    }

    private static boolean isExpired(WebInviteEntity invite) {
        return invite.getExpiresAt().isBefore(Instant.now());
    }
}
