package com.bidflow.notification.messaging;

import com.bidflow.notification.service.NotificationDispatchService;
import com.bidflow.notification.websocket.AuctionNotificationBroadcaster;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class KafkaNotificationListeners {

    private final AuctionNotificationBroadcaster broadcaster;
    private final NotificationDispatchService dispatchService;

    public KafkaNotificationListeners(
            AuctionNotificationBroadcaster broadcaster,
            NotificationDispatchService dispatchService
    ) {
        this.broadcaster = broadcaster;
        this.dispatchService = dispatchService;
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.bid-events}",
            groupId = "notification-service-bids",
            containerFactory = "bidKafkaListenerContainerFactory"
    )
    public void onBidPlaced(BidPlacedEvent event) {
        broadcaster.broadcast(event.auctionId(), "BID_PLACED", event);
        dispatchService.onBidPlaced(event);
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.auction-events}",
            groupId = "notification-service-auctions",
            containerFactory = "auctionKafkaListenerContainerFactory"
    )
    public void onAuctionEvent(AuctionEvent event) {
        var type = switch (event.eventType()) {
            case "AUCTION_STARTED" -> "AUCTION_STARTED";
            case "AUCTION_ENDED" -> "AUCTION_ENDED";
            case "AUCTION_PRICE_UPDATED" -> "AUCTION_PRICE_UPDATED";
            case "AUCTION_CREATED" -> "AUCTION_CREATED";
            case "AUCTION_ENDING_SOON" -> "AUCTION_ENDING_SOON";
            case "ORDER_CREATED" -> "ORDER_CREATED";
            default -> event.eventType();
        };
        broadcaster.broadcast(event.auctionId(), type, event);
        dispatchService.onAuctionEvent(event);
    }
}
