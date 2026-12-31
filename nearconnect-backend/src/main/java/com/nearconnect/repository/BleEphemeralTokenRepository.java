package com.nearconnect.repository;

import com.nearconnect.domain.BleEphemeralTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BleEphemeralTokenRepository extends JpaRepository<BleEphemeralTokenEntity, UUID> {

    Optional<BleEphemeralTokenEntity> findTopByUserIdAndExpiresAtAfterOrderByIssuedAtDesc(
            UUID userId,
            Instant minValidUntil
    );

    @Query("""
            SELECT t FROM BleEphemeralTokenEntity t
            JOIN FETCH t.user u
            WHERE t.tokenHex IN :tokenHexes
              AND t.expiresAt > :cutoff
              AND u.discoverable = true
              AND u.adultConfirmed = true
            """)
    List<BleEphemeralTokenEntity> findActiveTokens(
            @Param("tokenHexes") Collection<String> tokenHexes,
            @Param("cutoff") Instant cutoff
    );

    @Modifying
    @Query("DELETE FROM BleEphemeralTokenEntity t WHERE t.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);

    @Modifying
    @Query("DELETE FROM BleEphemeralTokenEntity t WHERE t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
