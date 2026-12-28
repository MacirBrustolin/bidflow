package com.bidflow.notification.messaging;

import com.bidflow.notification.service.NotificationDispatchService;
import com.bidflow.notification.websocket.AuctionNotificationBroadcaster;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
public class KafkaNotificationListeners {

    static final String BID_CONSUMER_GROUP = "notification-service-bids";
    static final String AUCTION_CONSUMER_GROUP = "notification-service-auctions";

    private final AuctionNotificationBroadcaster broadcaster;
    private final NotificationDispatchService dispatchService;
    private final KafkaConsumerIdempotency idempotency;

    public KafkaNotificationListeners(
            AuctionNotificationBroadcaster broadcaster,
            NotificationDispatchService dispatchService,
            KafkaConsumerIdempotency idempotency
    ) {
        this.broadcaster = broadcaster;
        this.dispatchService = dispatchService;
        this.idempotency = idempotency;
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.bid-events}",
            groupId = BID_CONSUMER_GROUP
    )
    public void onBidPlaced(
            @Payload BidPlacedEvent event,
            @Header(name = KafkaConsumerIdempotency.EVENT_ID_HEADER, required = false) String eventId,
            ConsumerRecordMetadata metadata
    ) {
        idempotency.processOnce(BID_CONSUMER_GROUP, eventId, metadata, () -> {
            broadcaster.broadcast(event.auctionId(), "BID_PLACED", event);
            dispatchService.onBidPlaced(event);
        });
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.auction-events}",
            groupId = AUCTION_CONSUMER_GROUP
    )
    public void onAuctionEvent(
            @Payload AuctionEvent event,
            @Header(name = KafkaConsumerIdempotency.EVENT_ID_HEADER, required = false) String eventId,
            ConsumerRecordMetadata metadata
    ) {
        idempotency.processOnce(AUCTION_CONSUMER_GROUP, eventId, metadata, () -> {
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
        });
    }
}
