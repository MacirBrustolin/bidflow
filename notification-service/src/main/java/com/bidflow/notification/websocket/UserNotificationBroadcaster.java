package com.bidflow.notification.websocket;

import com.bidflow.notification.domain.UserNotification;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class UserNotificationBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    public UserNotificationBroadcaster(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void push(UserNotification notification) {
        messagingTemplate.convertAndSend(
                "/topic/users." + notification.getUserId(),
                Map.of(
                        "type", "USER_NOTIFICATION",
                        "notification", Map.of(
                                "id", notification.getId(),
                                "title", notification.getTitle(),
                                "body", notification.getBody(),
                                "auctionId", notification.getAuctionId(),
                                "orderId", notification.getOrderId(),
                                "read", notification.isRead(),
                                "createdAt", notification.getCreatedAt()
                        )
                )
        );
    }
}
