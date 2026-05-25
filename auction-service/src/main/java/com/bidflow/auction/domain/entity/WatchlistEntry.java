package com.bidflow.auction.domain.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "watchlist")
@IdClass(WatchlistEntryId.class)
public class WatchlistEntry {

    @Id
    @Column(name = "user_id", nullable = false)
    private String userId;

    @Id
    @Column(name = "auction_id", nullable = false)
    private UUID auctionId;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected WatchlistEntry() {
    }

    public WatchlistEntry(String userId, UUID auctionId) {
        this.userId = userId;
        this.auctionId = auctionId;
    }

    public String getUserId() {
        return userId;
    }

    public UUID getAuctionId() {
        return auctionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
