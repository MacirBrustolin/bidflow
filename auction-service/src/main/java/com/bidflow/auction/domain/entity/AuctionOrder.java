package com.bidflow.auction.domain.entity;

import com.bidflow.auction.domain.enums.OrderStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auction_orders")
public class AuctionOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID auctionId;

    @Column(nullable = false)
    private String sellerId;

    private String sellerUsername;

    @Column(nullable = false)
    private String buyerId;

    private String buyerUsername;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status = OrderStatus.PENDING_PAYMENT;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant paidAt;

    protected AuctionOrder() {
    }

    public static AuctionOrder fromWinningAuction(Auction auction, String buyerUsername) {
        var order = new AuctionOrder();
        order.auctionId = auction.getId();
        order.sellerId = auction.getSellerId();
        order.sellerUsername = auction.getSellerUsername();
        order.buyerId = auction.getWinningBidderId();
        order.buyerUsername = buyerUsername;
        order.amount = auction.getCurrentPrice();
        return order;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAuctionId() {
        return auctionId;
    }

    public String getSellerId() {
        return sellerId;
    }

    public String getSellerUsername() {
        return sellerUsername;
    }

    public String getBuyerId() {
        return buyerId;
    }

    public String getBuyerUsername() {
        return buyerUsername;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public boolean involves(String userId) {
        return buyerId.equals(userId) || sellerId.equals(userId);
    }

    public void markPaid() {
        status = OrderStatus.PAID;
        paidAt = Instant.now();
    }
}
