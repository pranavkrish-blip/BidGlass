package com.bidglass.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Tracks a user's watchlisted auction and optional start/ending-soon reminders.
 */
@Entity
@Table(
        name = "watches",
        uniqueConstraints = @UniqueConstraint(name = "uk_watch_user_auction", columnNames = {"userId", "auctionId"})
)
public class Watch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long auctionId;

    @Column(nullable = false)
    private boolean remindOnStart = false;

    @Column(nullable = false)
    private boolean endingSoonNotified = false;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Watch() {}

    public Watch(Long userId, Long auctionId, boolean remindOnStart) {
        this.userId = userId;
        this.auctionId = auctionId;
        this.remindOnStart = remindOnStart;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getAuctionId() { return auctionId; }
    public void setAuctionId(Long auctionId) { this.auctionId = auctionId; }

    public boolean isRemindOnStart() { return remindOnStart; }
    public void setRemindOnStart(boolean remindOnStart) { this.remindOnStart = remindOnStart; }

    public boolean isEndingSoonNotified() { return endingSoonNotified; }
    public void setEndingSoonNotified(boolean endingSoonNotified) { this.endingSoonNotified = endingSoonNotified; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
