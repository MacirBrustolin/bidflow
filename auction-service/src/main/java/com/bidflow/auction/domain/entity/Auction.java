package com.bidflow.auction.domain.entity;

import com.bidflow.auction.domain.enums.AuctionStatus;
import jakarta.persistence.*;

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

    private String sellerUsername;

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

    private Instant endsAt;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal minBidIncrement = BigDecimal.ONE;

    private String leadingBidderId;

    private String winningBidderId;

    private UUID winningBidId;

    @Column(precision = 19, scale = 2)
    private BigDecimal reservePrice;

    private Boolean reserveMet;

    @Column(nullable = false)
    private boolean endingSoonNotified = false;

    protected Auction() {
    }

    public Auction(
            String title,
            String description,
            String sellerId,
            BigDecimal startingPrice,
            BigDecimal minBidIncrement,
            Instant endsAt
    ) {
        this.title = title;
        this.description = description;
        this.sellerId = sellerId;
        this.startingPrice = startingPrice;
        this.currentPrice = startingPrice;
        this.minBidIncrement = minBidIncrement != null ? minBidIncrement : BigDecimal.ONE;
        this.endsAt = endsAt;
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

    public String getSellerUsername() {
        return sellerUsername;
    }

    public void setSellerUsername(String sellerUsername) {
        this.sellerUsername = sellerUsername;
    }

    public boolean isEndingSoonNotified() {
        return endingSoonNotified;
    }

    public void setEndingSoonNotified(boolean endingSoonNotified) {
        this.endingSoonNotified = endingSoonNotified;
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

    public Instant getEndsAt() {
        return endsAt;
    }

    public void setEndsAt(Instant endsAt) {
        this.endsAt = endsAt;
    }

    public BigDecimal getMinBidIncrement() {
        return minBidIncrement;
    }

    public void setMinBidIncrement(BigDecimal minBidIncrement) {
        this.minBidIncrement = minBidIncrement;
    }

    public BigDecimal minimumNextBid() {
        return currentPrice.add(minBidIncrement);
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

    public void acceptBid(BigDecimal amount, String bidderId) {
        this.currentPrice = amount;
        this.leadingBidderId = bidderId;
    }

    public boolean isWonBy(String bidderId, BigDecimal amount) {
        return bidderId.equals(winningBidderId) && amount.compareTo(currentPrice) == 0;
    }

    /**
     * O prazo vale pelo relógio, e não pela tarefa que encerra os leilões vencidos, que passa a cada 5 segundos.
     */
    public boolean isPastDeadline(Instant now) {
        return endsAt != null && !endsAt.isAfter(now);
    }

    public boolean isOwnedBy(String userId) {
        return sellerId.equals(userId);
    }

    public BigDecimal getReservePrice() {
        return reservePrice;
    }

    public void setReservePrice(BigDecimal reservePrice) {
        this.reservePrice = reservePrice;
    }

    public Boolean getReserveMet() {
        return reserveMet;
    }

    public void setReserveMet(Boolean reserveMet) {
        this.reserveMet = reserveMet;
    }

    public boolean hasReserve() {
        return reservePrice != null;
    }

    public void applyReserveOutcome() {
        if (reservePrice == null) {
            reserveMet = null;
            return;
        }
        reserveMet = currentPrice.compareTo(reservePrice) >= 0;
        if (!reserveMet) {
            winningBidderId = null;
            winningBidId = null;
        }
    }
}
