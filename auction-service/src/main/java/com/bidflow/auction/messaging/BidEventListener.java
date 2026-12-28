package com.bidflow.auction.messaging;

import com.bidflow.auction.domain.events.BidPlacedEvent;
import com.bidflow.auction.service.AuctionService;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
@Profile("!integration-test")
public class BidEventListener {

    static final String CONSUMER_GROUP = "auction-service";

    private final AuctionService auctionService;
    private final KafkaConsumerIdempotency idempotency;

    public BidEventListener(AuctionService auctionService, KafkaConsumerIdempotency idempotency) {
        this.auctionService = auctionService;
        this.idempotency = idempotency;
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.bid-events}",
            groupId = CONSUMER_GROUP
    )
    public void onBidPlaced(
            @Payload BidPlacedEvent event,
            @Header(name = KafkaConsumerIdempotency.EVENT_ID_HEADER, required = false) String eventId,
            ConsumerRecordMetadata metadata
    ) {
        idempotency.processOnce(CONSUMER_GROUP, eventId, metadata, () ->
                auctionService.applyBidPriceUpdate(
                        event.auctionId(),
                        event.amount(),
                        event.bidderId()
                )
        );
    }
}
