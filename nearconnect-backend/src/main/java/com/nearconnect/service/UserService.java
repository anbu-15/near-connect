package com.nearconnect.service;

import com.nearconnect.domain.UserDeviceEntity;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.dto.UserDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.UserDeviceRepository;
import com.nearconnect.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserDeviceRepository userDeviceRepository;

    public UserService(UserRepository userRepository, UserDeviceRepository userDeviceRepository) {
        this.userRepository = userRepository;
        this.userDeviceRepository = userDeviceRepository;
    }

    @Transactional(readOnly = true)
    public UserEntity getRequiredUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
    }

    @Transactional(readOnly = true)
    public UserDtos.UserProfileResponse getProfile(UUID userId) {
        return toProfileResponse(getRequiredUser(userId));
    }

    @Transactional
    public UserDtos.UserProfileResponse completeOnboarding(UUID userId, UserDtos.OnboardingRequest request) {
        UserEntity user = getRequiredUser(userId);
        user.setAdultConfirmed(true);
        if (user.getAdultConfirmedAt() == null) {
            user.setAdultConfirmedAt(Instant.now());
        }
        user.setDisplayName(request.displayName().trim());
        user.setInstagramUsername(normalizeInstagram(request.instagramUsername()));
        return toProfileResponse(userRepository.save(user));
    }

    @Transactional
    public UserDtos.UserProfileResponse updateProfile(UUID userId, UserDtos.UpdateProfileRequest request) {
        UserEntity user = getRequiredUser(userId);
        if (!user.isAdultConfirmed()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ONBOARDING_REQUIRED", "Complete 18+ onboarding first");
        }
        user.setDisplayName(request.displayName().trim());
        user.setInstagramUsername(normalizeInstagram(request.instagramUsername()));
        return toProfileResponse(userRepository.save(user));
    }

    @Transactional
    public void registerFcmToken(UUID userId, UserDtos.RegisterFcmTokenRequest request) {
        UserEntity user = getRequiredUser(userId);
        String token = request.fcmToken().trim();
        UserDeviceEntity device = userDeviceRepository.findByFcmToken(token)
                .orElseGet(UserDeviceEntity::new);
        device.setUser(user);
        device.setFcmToken(token);
        device.setPlatform(request.platform());
        userDeviceRepository.save(device);
    }

    @Transactional
    public void deleteAccount(UUID userId) {
        UserEntity user = getRequiredUser(userId);
        userRepository.delete(user);
    }

    public static boolean isOnboardingComplete(UserEntity user) {
        return user.isAdultConfirmed()
                && user.getDisplayName() != null && !user.getDisplayName().isBlank()
                && user.getInstagramUsername() != null && !user.getInstagramUsername().isBlank();
    }

    public static UserDtos.UserProfileResponse toProfileResponse(UserEntity user) {
        return new UserDtos.UserProfileResponse(
                user.getId(),
                user.getDisplayName(),
                user.getInstagramUsername(),
                user.isAdultConfirmed(),
                isOnboardingComplete(user),
                user.isDiscoverable()
        );
    }

    private static String normalizeInstagram(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
