package com.bidflow.notification.messaging;

import com.bidflow.notification.service.NotificationDispatchService;
import com.bidflow.notification.websocket.AuctionNotificationBroadcaster;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationListenersTest {

    @Mock
    private AuctionNotificationBroadcaster broadcaster;

    @Mock
    private NotificationDispatchService dispatchService;

    @Mock
    private KafkaConsumerIdempotency idempotency;

    private KafkaNotificationListeners listeners;

    @BeforeEach
    void setUp() {
        doAnswer(invocation -> {
            invocation.getArgument(2, Runnable.class).run();
            return null;
        }).when(idempotency).processOnce(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        listeners = new KafkaNotificationListeners(broadcaster, dispatchService, idempotency);
    }

    @Test
    void onBidPlaced_broadcastsToAuctionTopic() {
        var auctionId = UUID.randomUUID();
        var event = new BidPlacedEvent(
                UUID.randomUUID(),
                auctionId,
                "bidder-1",
                "bidder1",
                "bidder1@bidflow.com",
                new BigDecimal("99.00"),
                Instant.parse("2026-01-01T12:00:00Z"),
                "seller-1",
                "seller1",
                "Vintage watch",
                false
        );

        listeners.onBidPlaced(new ConsumerRecord<>("bidflow.bid.events", 0, 0L, auctionId.toString(), event));

        verify(broadcaster).broadcast(auctionId, "BID_PLACED", event);
        verify(dispatchService).onBidPlaced(event);
    }

    @Test
    void onAuctionEvent_mapsStartedType() {
        var auctionId = UUID.randomUUID();
        var event = new AuctionEvent(
                "AUCTION_STARTED",
                auctionId,
                "seller-1",
                "seller1",
                "Lot",
                "LIVE",
                new BigDecimal("50.00"),
                null,
                null,
                null,
                null,
                null,
                null,
                Instant.now(),
                null
        );

        listeners.onAuctionEvent(new ConsumerRecord<>("bidflow.auction.events", 0, 0L, auctionId.toString(), event));

        verify(broadcaster).broadcast(eq(auctionId), eq("AUCTION_STARTED"), eq(event));
        verify(dispatchService).onAuctionEvent(event);
    }
}
