package com.nearconnect.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "google_sub", nullable = false, unique = true, length = 128)
    private String googleSub;

    @Column(name = "display_name", nullable = false, length = 40)
    private String displayName;

    @Column(name = "instagram_username", nullable = false, length = 30)
    private String instagramUsername;

    @Column(name = "is_adult_confirmed", nullable = false)
    private boolean adultConfirmed;

    @Column(name = "adult_confirmed_at")
    private Instant adultConfirmedAt;

    @Column(name = "is_discoverable", nullable = false)
    private boolean discoverable;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getGoogleSub() { return googleSub; }
    public void setGoogleSub(String googleSub) { this.googleSub = googleSub; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getInstagramUsername() { return instagramUsername; }
    public void setInstagramUsername(String instagramUsername) { this.instagramUsername = instagramUsername; }
    public boolean isAdultConfirmed() { return adultConfirmed; }
    public void setAdultConfirmed(boolean adultConfirmed) { this.adultConfirmed = adultConfirmed; }
    public Instant getAdultConfirmedAt() { return adultConfirmedAt; }
    public void setAdultConfirmedAt(Instant adultConfirmedAt) { this.adultConfirmedAt = adultConfirmedAt; }
    public boolean isDiscoverable() { return discoverable; }
    public void setDiscoverable(boolean discoverable) { this.discoverable = discoverable; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
