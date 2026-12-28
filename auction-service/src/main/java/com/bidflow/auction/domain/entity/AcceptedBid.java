package com.bidflow.auction.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Gravado na mesma transação que muda o preço: ou os dois existem, ou nenhum. */
@Entity
@Table(name = "accepted_bids")
public class AcceptedBid {

    @Id
    private UUID bidId;

    @Column(nullable = false)
    private UUID auctionId;

    @Column(nullable = false)
    private String bidderId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    private String previousLeaderId;

    @Column(nullable = false)
    private Instant acceptedAt = Instant.now();

    protected AcceptedBid() {
    }

    public AcceptedBid(UUID bidId, UUID auctionId, String bidderId, BigDecimal amount, String previousLeaderId) {
        this.bidId = bidId;
        this.auctionId = auctionId;
        this.bidderId = bidderId;
        this.amount = amount;
        this.previousLeaderId = previousLeaderId;
    }

    public UUID getBidId() {
        return bidId;
    }

    public String getPreviousLeaderId() {
        return previousLeaderId;
    }
}
