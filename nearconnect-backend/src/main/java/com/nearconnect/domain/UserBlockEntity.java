package com.nearconnect.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "user_blocks")
public class UserBlockEntity {

    @EmbeddedId
    private UserBlockId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("blockerId")
    @JoinColumn(name = "blocker_id", nullable = false)
    private UserEntity blocker;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("blockedId")
    @JoinColumn(name = "blocked_id", nullable = false)
    private UserEntity blocked;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UserBlockId getId() { return id; }
    public void setId(UserBlockId id) { this.id = id; }
    public UserEntity getBlocker() { return blocker; }
    public void setBlocker(UserEntity blocker) { this.blocker = blocker; }
    public UserEntity getBlocked() { return blocked; }
    public void setBlocked(UserEntity blocked) { this.blocked = blocked; }
    public Instant getCreatedAt() { return createdAt; }
}
