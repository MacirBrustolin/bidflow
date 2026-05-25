package com.bidflow.notification.web.dto;

import com.bidflow.notification.domain.UserNotification;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        UUID auctionId,
        UUID orderId,
        boolean read,
        Instant createdAt
) {

    public static NotificationResponse from(UserNotification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getAuctionId(),
                notification.getOrderId(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
