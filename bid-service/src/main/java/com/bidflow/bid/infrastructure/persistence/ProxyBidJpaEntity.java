package com.bidflow.bid.infrastructure.persistence;

import com.bidflow.bid.domain.model.ProxyBid;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "proxy_bids")
@IdClass(ProxyBidId.class)
public class ProxyBidJpaEntity {

    @Id
    @Column(name = "auction_id", nullable = false)
    private UUID auctionId;

    @Id
    @Column(name = "bidder_id", nullable = false)
    private String bidderId;

    @Column(name = "max_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal maxAmount;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProxyBidJpaEntity() {
    }

    static ProxyBidJpaEntity from(ProxyBid proxyBid) {
        var entity = new ProxyBidJpaEntity();
        entity.auctionId = proxyBid.auctionId();
        entity.bidderId = proxyBid.bidderId();
        entity.maxAmount = proxyBid.maxAmount();
        entity.updatedAt = proxyBid.setAt();
        return entity;
    }

    ProxyBid toDomain() {
        return new ProxyBid(auctionId, bidderId, maxAmount, updatedAt);
    }
}
