package com.bidflow.auction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auctions")
public class Auction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private String sellerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuctionStatus status = AuctionStatus.DRAFT;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal startingPrice;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal currentPrice;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant startedAt;
    private Instant endedAt;

    /** Current high bidder while the auction is live. */
    private String leadingBidderId;

    /** Set when the auction ends. */
    private String winningBidderId;

    private UUID winningBidId;

    protected Auction() {
    }

    public Auction(String title, String description, String sellerId, BigDecimal startingPrice) {
        this.title = title;
        this.description = description;
        this.sellerId = sellerId;
        this.startingPrice = startingPrice;
        this.currentPrice = startingPrice;
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getSellerId() {
        return sellerId;
    }

    public AuctionStatus getStatus() {
        return status;
    }

    public BigDecimal getStartingPrice() {
        return startingPrice;
    }

    public void setStartingPrice(BigDecimal startingPrice) {
        this.startingPrice = startingPrice;
        this.currentPrice = startingPrice;
    }

    public BigDecimal getCurrentPrice() {
        return currentPrice;
    }

    public void setCurrentPrice(BigDecimal currentPrice) {
        this.currentPrice = currentPrice;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void markLive() {
        if (status != AuctionStatus.DRAFT) {
            throw new IllegalStateException("Only draft auctions can go live");
        }
        status = AuctionStatus.LIVE;
        startedAt = Instant.now();
    }

    public void markEnded() {
        if (status != AuctionStatus.LIVE) {
            throw new IllegalStateException("Only live auctions can be ended");
        }
        status = AuctionStatus.ENDED;
        endedAt = Instant.now();
        if (winningBidderId == null && leadingBidderId != null) {
            winningBidderId = leadingBidderId;
        }
    }

    public String getLeadingBidderId() {
        return leadingBidderId;
    }

    public void setLeadingBidderId(String leadingBidderId) {
        this.leadingBidderId = leadingBidderId;
    }

    public String getWinningBidderId() {
        return winningBidderId;
    }

    public void setWinningBidderId(String winningBidderId) {
        this.winningBidderId = winningBidderId;
    }

    public UUID getWinningBidId() {
        return winningBidId;
    }

    public void setWinningBidId(UUID winningBidId) {
        this.winningBidId = winningBidId;
    }

    public void recordWinningBid(UUID bidId, String bidderId) {
        this.winningBidId = bidId;
        this.winningBidderId = bidderId;
        this.leadingBidderId = bidderId;
    }

    public boolean isOwnedBy(String userId) {
        return sellerId.equals(userId);
    }
}
