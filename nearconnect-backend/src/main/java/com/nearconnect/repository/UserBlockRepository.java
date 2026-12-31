package com.nearconnect.repository;

import com.nearconnect.domain.UserBlockEntity;
import com.nearconnect.domain.UserBlockId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface UserBlockRepository extends JpaRepository<UserBlockEntity, UserBlockId> {

    @Query("""
            SELECT CASE WHEN b.id.blockerId = :userId THEN b.id.blockedId ELSE b.id.blockerId END
            FROM UserBlockEntity b
            WHERE b.id.blockerId = :userId OR b.id.blockedId = :userId
            """)
    Set<UUID> findAllBlockedPeerIds(@Param("userId") UUID userId);

    @Query("""
            SELECT COUNT(b) > 0 FROM UserBlockEntity b
            WHERE (b.id.blockerId = :userA AND b.id.blockedId = :userB)
               OR (b.id.blockerId = :userB AND b.id.blockedId = :userA)
            """)
    boolean existsBlockBetween(@Param("userA") UUID userA, @Param("userB") UUID userB);

    @Query("""
            SELECT b FROM UserBlockEntity b
            JOIN FETCH b.blocked
            WHERE b.id.blockerId = :blockerId
            ORDER BY b.createdAt DESC
            """)
    List<UserBlockEntity> findByBlockerIdWithBlockedUser(@Param("blockerId") UUID blockerId);
}
