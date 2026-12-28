package com.bidflow.bid.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "bid_idempotency",
        uniqueConstraints = @UniqueConstraint(columnNames = {"bidder_id", "idempotency_key"})
)
public class BidIdempotencyJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "bidder_id", nullable = false)
    private String bidderId;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "bid_id", nullable = false)
    private UUID bidId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected BidIdempotencyJpaEntity() {
    }

    public BidIdempotencyJpaEntity(String bidderId, String idempotencyKey, UUID bidId) {
        this.bidderId = bidderId;
        this.idempotencyKey = idempotencyKey;
        this.bidId = bidId;
    }

    public UUID getBidId() {
        return bidId;
    }
}
