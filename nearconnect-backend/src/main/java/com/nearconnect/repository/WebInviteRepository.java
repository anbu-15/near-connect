package com.nearconnect.repository;

import com.nearconnect.domain.WebInviteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WebInviteRepository extends JpaRepository<WebInviteEntity, UUID> {

    @Query("""
            SELECT w FROM WebInviteEntity w
            JOIN FETCH w.inviter
            WHERE w.inviteToken = :token
            """)
    Optional<WebInviteEntity> findByInviteTokenWithInviter(@Param("token") String token);

    long countByInviterIdAndCreatedAtAfter(UUID inviterId, Instant since);
}
