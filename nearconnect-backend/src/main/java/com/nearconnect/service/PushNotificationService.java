package com.nearconnect.service;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.nearconnect.domain.UserDeviceEntity;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.repository.UserDeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PushNotificationService {

    private static final Logger log = LoggerFactory.getLogger(PushNotificationService.class);

    private final ObjectProvider<FirebaseMessaging> firebaseMessagingProvider;
    private final UserDeviceRepository deviceRepository;

    public PushNotificationService(
            ObjectProvider<FirebaseMessaging> firebaseMessagingProvider,
            UserDeviceRepository deviceRepository
    ) {
        this.firebaseMessagingProvider = firebaseMessagingProvider;
        this.deviceRepository = deviceRepository;
    }

    public void sendConnectionRequestNotification(UUID requestId, UserEntity sender, UserEntity receiver) {
        sendToUser(
                receiver.getId(),
                "New NearConnect request",
                sender.getDisplayName() + " wants to share Instagram handles",
                Map.of(
                        "type", "CONNECTION_REQUEST",
                        "requestId", requestId.toString(),
                        "senderUserId", sender.getId().toString(),
                        "senderDisplayName", sender.getDisplayName()
                )
        );
    }

    public void sendConnectionAcceptedNotification(UUID requestId, UserEntity accepter, UserEntity originalSender) {
        sendToUser(
                originalSender.getId(),
                "Connection accepted",
                accepter.getDisplayName() + " accepted! Open NearConnect to view their Instagram.",
                Map.of(
                        "type", "CONNECTION_ACCEPTED",
                        "requestId", requestId.toString(),
                        "matchedUserId", accepter.getId().toString(),
                        "matchedDisplayName", accepter.getDisplayName()
                )
        );
    }

    private void sendToUser(UUID userId, String title, String body, Map<String, String> data) {
        FirebaseMessaging messaging = firebaseMessagingProvider.getIfAvailable();
        if (messaging == null) {
            log.debug("Skipping FCM push for user {} (FirebaseMessaging not configured)", userId);
            return;
        }

        List<UserDeviceEntity> devices = deviceRepository.findByUserId(userId);
        for (UserDeviceEntity device : devices) {
            Message message = Message.builder()
                    .setToken(device.getFcmToken())
                    .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                    .putAllData(data)
                    .setAndroidConfig(AndroidConfig.builder()
                            .setPriority(AndroidConfig.Priority.HIGH)
                            .build())
                    .build();
            try {
                messaging.send(message);
            } catch (FirebaseMessagingException ex) {
                if (ex.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                        || ex.getMessagingErrorCode() == MessagingErrorCode.INVALID_ARGUMENT) {
                    deviceRepository.delete(device);
                } else {
                    log.warn("Failed to send FCM push to user {}: {}", userId, ex.getMessage());
                }
            }
        }
    }
}
