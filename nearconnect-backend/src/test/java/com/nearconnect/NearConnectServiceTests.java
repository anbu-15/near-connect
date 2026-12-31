package com.nearconnect;

import com.nearconnect.config.AppProperties;
import com.nearconnect.domain.BleEphemeralTokenEntity;
import com.nearconnect.domain.ConnectionRequestEntity;
import com.nearconnect.domain.ConnectionStatus;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.domain.WebInviteEntity;
import com.nearconnect.dto.ConnectionDtos;
import com.nearconnect.dto.DiscoveryDtos;
import com.nearconnect.dto.InviteDtos;
import com.nearconnect.dto.RadarDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.BleEphemeralTokenRepository;
import com.nearconnect.repository.ConnectionRequestRepository;
import com.nearconnect.repository.UserBlockRepository;
import com.nearconnect.repository.UserRepository;
import com.nearconnect.repository.WebInviteRepository;
import com.nearconnect.security.JwtService;
import com.nearconnect.service.ConnectionService;
import com.nearconnect.service.DiscoveryService;
import com.nearconnect.service.EphemeralRadarService;
import com.nearconnect.service.InviteService;
import com.nearconnect.service.PushNotificationService;
import com.nearconnect.service.RealtimeEventService;
import com.nearconnect.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NearConnectServiceTests {

    @Mock
    private UserService userService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BleEphemeralTokenRepository tokenRepository;
    @Mock
    private UserBlockRepository blockRepository;
    @Mock
    private ConnectionRequestRepository requestRepository;
    @Mock
    private WebInviteRepository inviteRepository;
    @Mock
    private PushNotificationService pushService;
    @Mock
    private RealtimeEventService realtimeService;

    private AppProperties testProperties() {
        return new AppProperties(
                new AppProperties.Jwt("test-only-secret-key-at-least-32-bytes-long-123456", 60, 30),
                new AppProperties.Google(List.of()),
                new AppProperties.Firebase(""),
                new AppProperties.Discovery(15, 2),
                new AppProperties.Safety(10)
        );
    }

    private UserEntity makeUser(UUID id, String displayName, String igUsername, boolean discoverable) {
        UserEntity u = new UserEntity();
        ReflectionTestUtils.setField(u, "id", id);
        u.setGoogleSub("sub-" + id);
        u.setDisplayName(displayName);
        u.setInstagramUsername(igUsername);
        u.setAdultConfirmed(true);
        u.setDiscoverable(discoverable);
        return u;
    }

    @Test
    void jwtSeparatesAccessAndRefreshTokens() {
        JwtService jwtService = new JwtService(testProperties());
        UUID userId = UUID.randomUUID();
        String access = jwtService.createAccessToken(userId);
        String refresh = jwtService.createRefreshToken(userId);

        assertEquals(userId, jwtService.parseAccessToken(access));
        assertEquals(userId, jwtService.parseRefreshToken(refresh));
        assertThrows(Exception.class, () -> jwtService.parseAccessToken(refresh));
    }

    @Test
    void resolveNearbyFiltersBlockedUsersAndOmitsInstagram() {
        DiscoveryService discoveryService = new DiscoveryService(
                userService, userRepository, tokenRepository, blockRepository, requestRepository, testProperties()
        );
        UUID meId = UUID.randomUUID();
        UUID visibleId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        UserEntity me = makeUser(meId, "Me", "me_ig", true);
        UserEntity visible = makeUser(visibleId, "Alex", "secret_alex_ig", true);
        UserEntity blocked = makeUser(blockedId, "Blocked", "blocked_ig", true);

        BleEphemeralTokenEntity visibleToken = new BleEphemeralTokenEntity();
        visibleToken.setUser(visible);
        visibleToken.setTokenHex("0123456789ab");
        visibleToken.setIssuedAt(Instant.now());
        visibleToken.setExpiresAt(Instant.now().plus(15, ChronoUnit.MINUTES));

        BleEphemeralTokenEntity blockedToken = new BleEphemeralTokenEntity();
        blockedToken.setUser(blocked);
        blockedToken.setTokenHex("fedcba987654");
        blockedToken.setIssuedAt(Instant.now());
        blockedToken.setExpiresAt(Instant.now().plus(15, ChronoUnit.MINUTES));

        when(userService.getRequiredUser(meId)).thenReturn(me);
        when(tokenRepository.findActiveTokens(any(), any())).thenReturn(List.of(visibleToken, blockedToken));
        when(blockRepository.findAllBlockedPeerIds(meId)).thenReturn(Set.of(blockedId));
        when(requestRepository.findPeerIdsWithPendingOrAccepted(meId)).thenReturn(List.of());

        DiscoveryDtos.ResolveNearbyResponse response = discoveryService.resolveNearby(
                meId,
                List.of("0123456789AB", "fedcba987654", "invalid")
        );

        assertEquals(1, response.users().size());
        assertEquals("Alex", response.users().get(0).displayName());
        assertEquals(visibleId, response.users().get(0).userId());
        assertFalse(response.users().get(0).connectionActiveOrPending());
    }

    @Test
    void connectionServiceEnforcesHourlyRateLimitAndRevealsIgOnlyAfterAccept() {
        ConnectionService connectionService = new ConnectionService(
                userService, requestRepository, blockRepository, pushService, realtimeService, testProperties()
        );
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UserEntity sender = makeUser(senderId, "Sam", "sam_ig", true);
        UserEntity receiver = makeUser(receiverId, "Maya", "maya_ig", true);

        when(userService.getRequiredUser(senderId)).thenReturn(sender);
        when(userService.getRequiredUser(receiverId)).thenReturn(receiver);
        when(blockRepository.existsBlockBetween(senderId, receiverId)).thenReturn(false);
        when(requestRepository.existsActiveConnectionOrPending(senderId, receiverId)).thenReturn(false);
        when(requestRepository.countBySenderIdAndCreatedAtAfter(any(), any())).thenReturn(10L);

        ApiException ex = assertThrows(ApiException.class, () -> connectionService.sendRequest(senderId, receiverId));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());

        UUID requestId = UUID.randomUUID();
        ConnectionRequestEntity pending = new ConnectionRequestEntity();
        ReflectionTestUtils.setField(pending, "id", requestId);
        pending.setSender(sender);
        pending.setReceiver(receiver);
        pending.setStatus(ConnectionStatus.PENDING);

        when(requestRepository.findById(requestId)).thenReturn(Optional.of(pending));
        when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ConnectionDtos.ConnectionRequestResponse accepted = connectionService.respond(
                receiverId, requestId, ConnectionDtos.ConnectionAction.ACCEPT
        );
        assertEquals("ACCEPTED", accepted.status());
        verify(pushService).sendConnectionAcceptedNotification(requestId, receiver, sender);

        when(blockRepository.findAllBlockedPeerIds(senderId)).thenReturn(Set.of());
        when(requestRepository.findAcceptedForUser(senderId)).thenReturn(List.of(pending));
        ConnectionDtos.MatchesResponse matches = connectionService.getMatches(senderId);
        assertEquals(1, matches.matches().size());
        assertEquals("maya_ig", matches.matches().get(0).instagramUsername());
        assertTrue(matches.matches().get(0).userId().equals(receiverId));
    }

    @Test
    void webInviteCreatesTokenAndRevealsInviterInstagramOnAccept() {
        InviteService inviteService = new InviteService(
                userService, userRepository, inviteRepository, requestRepository, pushService, testProperties()
        );
        UUID inviterId = UUID.randomUUID();
        UserEntity inviter = makeUser(inviterId, "Alex", "alex_ig", false);

        when(userService.getRequiredUser(inviterId)).thenReturn(inviter);
        when(inviteRepository.countByInviterIdAndCreatedAtAfter(any(), any())).thenReturn(0L);
        when(inviteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InviteDtos.CreateInviteResponse created = inviteService.createInvite(inviterId);
        assertTrue(created.sharePath().startsWith("/c/"));

        WebInviteEntity stored = new WebInviteEntity();
        stored.setInviter(inviter);
        stored.setInviteToken(created.inviteToken());
        stored.setStatus(ConnectionStatus.PENDING);
        stored.setExpiresAt(Instant.now().plus(15, ChronoUnit.MINUTES));

        when(inviteRepository.findByInviteTokenWithInviter(created.inviteToken())).thenReturn(Optional.of(stored));
        when(userRepository.save(any())).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", UUID.randomUUID());
            return u;
        });
        when(requestRepository.save(any())).thenAnswer(inv -> {
            ConnectionRequestEntity r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", UUID.randomUUID());
            return r;
        });

        InviteDtos.AcceptInviteResponse accepted = inviteService.acceptInvite(
                created.inviteToken(),
                new InviteDtos.AcceptInviteRequest(true, "Jordan", "jordan_ig")
        );
        assertEquals("Alex", accepted.inviterDisplayName());
        assertEquals("alex_ig", accepted.inviterInstagramUsername());
        assertEquals(ConnectionStatus.ACCEPTED, stored.getStatus());
    }

    @Test
    void ephemeralRadarMatchesRoomAndNearbyGridWithoutExposingBlockedUsers() {
        EphemeralRadarService radarService = new EphemeralRadarService(
                userService, userRepository, blockRepository, requestRepository, realtimeService
        );
        UUID userAId = UUID.randomUUID();
        UUID userBId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();
        UserEntity userA = makeUser(userAId, "Alex", "alex_ig", false);
        UserEntity userB = makeUser(userBId, "Maya", "maya_ig", false);
        UserEntity blocked = makeUser(blockedId, "Blocked", "blocked_ig", false);

        when(userService.getRequiredUser(userAId)).thenReturn(userA);
        when(userService.getRequiredUser(userBId)).thenReturn(userB);
        when(userService.getRequiredUser(blockedId)).thenReturn(blocked);
        when(blockRepository.findAllBlockedPeerIds(any())).thenReturn(Set.of(blockedId));
        when(requestRepository.findPeerIdsWithPendingOrAccepted(any())).thenReturn(List.of());

        radarService.heartbeat(userAId, new RadarDtos.RadarHeartbeatRequest(true, null, null, "CAFE1", 1000, "Coffee"));
        radarService.heartbeat(blockedId, new RadarDtos.RadarHeartbeatRequest(true, null, null, "CAFE1", 1000, ""));
        RadarDtos.RadarNearbyResponse bView = radarService.heartbeat(
                userBId, new RadarDtos.RadarHeartbeatRequest(true, null, null, "CAFE1", 1000, "")
        );

        assertTrue(bView.discoverable());
        assertEquals(1, bView.users().size());
        assertEquals("Alex", bView.users().get(0).displayName());
        assertEquals("Near", bView.users().get(0).proximity());
        assertEquals("Coffee", bView.users().get(0).vibe());
    }

    @Test
    void mutualSwipeAutoAcceptsPendingReverseRequest() {
        ConnectionService connectionService = new ConnectionService(
                userService, requestRepository, blockRepository, pushService, realtimeService, testProperties()
        );
        UUID userAId = UUID.randomUUID();
        UUID userBId = UUID.randomUUID();
        UserEntity userA = makeUser(userAId, "Sam", "sam_ig", true);
        UserEntity userB = makeUser(userBId, "Maya", "maya_ig", true);

        ConnectionRequestEntity existingBtoA = new ConnectionRequestEntity();
        UUID existingId = UUID.randomUUID();
        ReflectionTestUtils.setField(existingBtoA, "id", existingId);
        existingBtoA.setSender(userB);
        existingBtoA.setReceiver(userA);
        existingBtoA.setStatus(ConnectionStatus.PENDING);

        when(userService.getRequiredUser(userAId)).thenReturn(userA);
        when(userService.getRequiredUser(userBId)).thenReturn(userB);
        when(blockRepository.existsBlockBetween(userAId, userBId)).thenReturn(false);
        when(requestRepository.findPendingRequest(userBId, userAId)).thenReturn(Optional.of(existingBtoA));
        when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ConnectionDtos.ConnectionRequestResponse res = connectionService.sendRequest(userAId, userBId);
        assertEquals("ACCEPTED", res.status());
        assertEquals(ConnectionStatus.ACCEPTED, existingBtoA.getStatus());
    }
}
