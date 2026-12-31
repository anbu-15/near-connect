package com.nearconnect.service;

import com.nearconnect.config.AppProperties;
import com.nearconnect.domain.ConnectionRequestEntity;
import com.nearconnect.domain.ConnectionStatus;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.dto.ConnectionDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.ConnectionRequestRepository;
import com.nearconnect.repository.UserBlockRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ConnectionService {

    private final UserService userService;
    private final ConnectionRequestRepository requestRepository;
    private final UserBlockRepository blockRepository;
    private final PushNotificationService pushService;
    private final RealtimeEventService realtimeService;
    private final AppProperties properties;

    public ConnectionService(
            UserService userService,
            ConnectionRequestRepository requestRepository,
            UserBlockRepository blockRepository,
            PushNotificationService pushService,
            RealtimeEventService realtimeService,
            AppProperties properties
    ) {
        this.userService = userService;
        this.requestRepository = requestRepository;
        this.blockRepository = blockRepository;
        this.pushService = pushService;
        this.realtimeService = realtimeService;
        this.properties = properties;
    }

    @Transactional
    public ConnectionDtos.ConnectionRequestResponse sendRequest(UUID senderId, UUID targetUserId) {
        if (senderId.equals(targetUserId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SELF_CONNECT", "Cannot connect with yourself");
        }

        UserEntity sender = userService.getRequiredUser(senderId);
        if (!UserService.isOnboardingComplete(sender)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ONBOARDING_REQUIRED", "Complete 18+ onboarding first");
        }

        UserEntity receiver = userService.getRequiredUser(targetUserId);
        if (!UserService.isOnboardingComplete(receiver) || !receiver.isDiscoverable()) {
            throw new ApiException(HttpStatus.CONFLICT, "USER_NOT_DISCOVERABLE", "User is not currently discoverable");
        }

        if (blockRepository.existsBlockBetween(senderId, targetUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "USER_BLOCKED", "Connection is not allowed");
        }

        // Mutual swipe: if target already sent a pending request to sender, accept immediately
        var reversePending = requestRepository.findPendingRequest(targetUserId, senderId);
        if (reversePending.isPresent()) {
            ConnectionRequestEntity existing = reversePending.get();
            existing.setStatus(ConnectionStatus.ACCEPTED);
            existing.setRespondedAt(Instant.now());
            ConnectionRequestEntity accepted = requestRepository.save(existing);

            pushService.sendConnectionAcceptedNotification(accepted.getId(), sender, receiver);
            realtimeService.sendEvent(
                    receiver.getId(),
                    "CONNECTION_RESPONDED",
                    java.util.Map.of(
                            "requestId", accepted.getId().toString(),
                            "status", ConnectionStatus.ACCEPTED.name(),
                            "displayName", sender.getDisplayName()
                    )
            );
            realtimeService.sendEvent(
                    sender.getId(),
                    "CONNECTION_RESPONDED",
                    java.util.Map.of(
                            "requestId", accepted.getId().toString(),
                            "status", ConnectionStatus.ACCEPTED.name(),
                            "displayName", receiver.getDisplayName()
                    )
            );
            return new ConnectionDtos.ConnectionRequestResponse(
                    accepted.getId(),
                    accepted.getStatus().name(),
                    accepted.getCreatedAt()
            );
        }

        if (requestRepository.existsActiveConnectionOrPending(senderId, targetUserId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONNECTION_EXISTS", "Already connected or request pending");
        }

        Instant oneHourAgo = Instant.now().minus(1, ChronoUnit.HOURS);
        long sentLastHour = requestRepository.countBySenderIdAndCreatedAtAfter(senderId, oneHourAgo);
        if (sentLastHour >= properties.safety().maxRequestsPerHour()) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMIT_EXCEEDED",
                    "Hourly connection request limit reached. Please try again later."
            );
        }

        ConnectionRequestEntity entity = new ConnectionRequestEntity();
        entity.setSender(sender);
        entity.setReceiver(receiver);
        entity.setStatus(ConnectionStatus.PENDING);
        ConnectionRequestEntity saved = requestRepository.save(entity);

        pushService.sendConnectionRequestNotification(saved.getId(), sender, receiver);
        realtimeService.sendEvent(
                receiver.getId(),
                "CONNECTION_REQUEST",
                java.util.Map.of(
                        "requestId", saved.getId().toString(),
                        "senderUserId", sender.getId().toString(),
                        "senderDisplayName", sender.getDisplayName()
                )
        );

        return new ConnectionDtos.ConnectionRequestResponse(
                saved.getId(),
                saved.getStatus().name(),
                saved.getCreatedAt()
        );
    }

    @Transactional
    public ConnectionDtos.ConnectionRequestResponse respond(
            UUID responderId,
            UUID requestId,
            ConnectionDtos.ConnectionAction action
    ) {
        ConnectionRequestEntity request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND", "Request not found"));

        if (!request.getReceiver().getId().equals(responderId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_RECIPIENT", "Only the recipient can respond");
        }

        if (request.getStatus() != ConnectionStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_RESPONDED", "Request is no longer pending");
        }

        if (blockRepository.existsBlockBetween(request.getSender().getId(), responderId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "USER_BLOCKED", "Action blocked");
        }

        request.setStatus(action == ConnectionDtos.ConnectionAction.ACCEPT
                ? ConnectionStatus.ACCEPTED
                : ConnectionStatus.DECLINED);
        request.setRespondedAt(Instant.now());
        ConnectionRequestEntity saved = requestRepository.save(request);

        if (saved.getStatus() == ConnectionStatus.ACCEPTED) {
            pushService.sendConnectionAcceptedNotification(
                    saved.getId(),
                    saved.getReceiver(),
                    saved.getSender()
            );
        }
        realtimeService.sendEvent(
                saved.getSender().getId(),
                "CONNECTION_RESPONDED",
                java.util.Map.of(
                        "requestId", saved.getId().toString(),
                        "status", saved.getStatus().name(),
                        "displayName", saved.getReceiver().getDisplayName()
                )
        );

        return new ConnectionDtos.ConnectionRequestResponse(
                saved.getId(),
                saved.getStatus().name(),
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public ConnectionDtos.IncomingRequestsResponse getIncomingRequests(UUID userId) {
        Set<UUID> blockedPeers = blockRepository.findAllBlockedPeerIds(userId);
        List<ConnectionDtos.IncomingRequestDto> requests = requestRepository.findIncomingPending(userId)
                .stream()
                .filter(req -> !blockedPeers.contains(req.getSender().getId()))
                .map(req -> new ConnectionDtos.IncomingRequestDto(
                        req.getId(),
                        req.getSender().getId(),
                        req.getSender().getDisplayName(),
                        req.getCreatedAt()
                ))
                .toList();
        return new ConnectionDtos.IncomingRequestsResponse(requests);
    }

    @Transactional(readOnly = true)
    public ConnectionDtos.MatchesResponse getMatches(UUID userId) {
        Set<UUID> blockedPeers = blockRepository.findAllBlockedPeerIds(userId);
        List<ConnectionDtos.MatchedUserDto> matches = requestRepository.findAcceptedForUser(userId)
                .stream()
                .map(req -> {
                    UserEntity other = req.getSender().getId().equals(userId)
                            ? req.getReceiver()
                            : req.getSender();
                    return new MatchProjection(req.getId(), other, req.getRespondedAt());
                })
                .filter(m -> !blockedPeers.contains(m.other().getId()))
                .map(m -> new ConnectionDtos.MatchedUserDto(
                        m.requestId(),
                        m.other().getId(),
                        m.other().getDisplayName(),
                        m.other().getInstagramUsername(),
                        m.connectedAt()
                ))
                .toList();
        return new ConnectionDtos.MatchesResponse(matches);
    }

    private record MatchProjection(UUID requestId, UserEntity other, Instant connectedAt) {
    }
}
