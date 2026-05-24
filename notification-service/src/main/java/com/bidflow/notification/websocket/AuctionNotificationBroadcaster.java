package com.bidflow.notification.websocket;

import com.bidflow.notification.messaging.LiveNotification;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class AuctionNotificationBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    public AuctionNotificationBroadcaster(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void broadcast(UUID auctionId, String type, Object payload) {
        final String destination = "/topic/auctions/" + auctionId;
        messagingTemplate.convertAndSend(destination, new LiveNotification(type, payload, Instant.now()));
    }
}