package com.bidflow.notification.websocket;

import com.bidflow.notification.messaging.LiveNotification;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class AuctionNotificationBroadcaster {

    private final LiveMessageRelay relay;

    public AuctionNotificationBroadcaster(LiveMessageRelay relay) {
        this.relay = relay;
    }

    public void broadcast(UUID auctionId, String type, Object payload) {
        final String destination = "/topic/auctions/" + auctionId;
        relay.sendToAll(destination, new LiveNotification(type, payload, Instant.now()));
    }
}
