package com.bidflow.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_notifications")
public class UserNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 2000)
    private String body;

    private UUID auctionId;

    private UUID orderId;

    @Column(name = "read_flag", nullable = false)
    private boolean read = false;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected UserNotification() {
    }

    public static UserNotification create(
            String userId,
            String type,
            String title,
            String body,
            UUID auctionId,
            UUID orderId
    ) {
        var notification = new UserNotification();
        notification.userId = userId;
        notification.type = type;
        notification.title = title;
        notification.body = body;
        notification.auctionId = auctionId;
        notification.orderId = orderId;
        return notification;
    }

    public UUID getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public UUID getAuctionId() {
        return auctionId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public boolean isRead() {
        return read;
    }

    public void markRead() {
        read = true;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
