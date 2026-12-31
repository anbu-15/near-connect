package com.nearconnect.repository;

import com.nearconnect.domain.UserDeviceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserDeviceRepository extends JpaRepository<UserDeviceEntity, UUID> {
    Optional<UserDeviceEntity> findByFcmToken(String fcmToken);
    List<UserDeviceEntity> findByUserId(UUID userId);
}
