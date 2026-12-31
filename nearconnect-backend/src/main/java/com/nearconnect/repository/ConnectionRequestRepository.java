package com.nearconnect.repository;

import com.nearconnect.domain.ConnectionRequestEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConnectionRequestRepository extends JpaRepository<ConnectionRequestEntity, UUID> {

    long countBySenderIdAndCreatedAtAfter(UUID senderId, Instant since);

    @Query("""
            SELECT r FROM ConnectionRequestEntity r
            JOIN FETCH r.sender
            JOIN FETCH r.receiver
            WHERE r.sender.id = :senderId
              AND r.receiver.id = :receiverId
              AND r.status = 'PENDING'
            """)
    Optional<ConnectionRequestEntity> findPendingRequest(
            @Param("senderId") UUID senderId,
            @Param("receiverId") UUID receiverId
    );

    @Query("""
            SELECT COUNT(r) > 0 FROM ConnectionRequestEntity r
            WHERE ((r.sender.id = :userA AND r.receiver.id = :userB)
                OR (r.sender.id = :userB AND r.receiver.id = :userA))
              AND r.status IN ('PENDING', 'ACCEPTED')
            """)
    boolean existsActiveConnectionOrPending(@Param("userA") UUID userA, @Param("userB") UUID userB);

    @Query("""
            SELECT r FROM ConnectionRequestEntity r
            JOIN FETCH r.sender s
            WHERE r.receiver.id = :receiverId
              AND r.status = 'PENDING'
            ORDER BY r.createdAt DESC
            """)
    List<ConnectionRequestEntity> findIncomingPending(@Param("receiverId") UUID receiverId);

    @Query("""
            SELECT r FROM ConnectionRequestEntity r
            JOIN FETCH r.sender
            JOIN FETCH r.receiver
            WHERE (r.sender.id = :userId OR r.receiver.id = :userId)
              AND r.status = 'ACCEPTED'
            ORDER BY r.respondedAt DESC
            """)
    List<ConnectionRequestEntity> findAcceptedForUser(@Param("userId") UUID userId);

    @Query("""
            SELECT CASE WHEN r.sender.id = :userId THEN r.receiver.id ELSE r.sender.id END
            FROM ConnectionRequestEntity r
            WHERE (r.sender.id = :userId OR r.receiver.id = :userId)
              AND r.status IN ('PENDING', 'ACCEPTED')
            """)
    List<UUID> findPeerIdsWithPendingOrAccepted(@Param("userId") UUID userId);

    @Modifying
    @Query("""
            UPDATE ConnectionRequestEntity r
            SET r.status = 'CANCELED', r.respondedAt = :now
            WHERE ((r.sender.id = :userA AND r.receiver.id = :userB)
                OR (r.sender.id = :userB AND r.receiver.id = :userA))
              AND r.status IN ('PENDING', 'ACCEPTED')
            """)
    void cancelAllBetween(@Param("userA") UUID userA, @Param("userB") UUID userB, @Param("now") Instant now);
}
