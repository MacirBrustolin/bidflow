package com.bidflow.auction.messaging;

import com.bidflow.auction.domain.events.BidPlacedEvent;
import com.bidflow.auction.service.AuctionService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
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
            groupId = CONSUMER_GROUP,
            containerFactory = "bidEventKafkaListenerContainerFactory"
    )
    public void onBidPlaced(ConsumerRecord<String, BidPlacedEvent> record) {
        idempotency.processOnce(CONSUMER_GROUP, record, () ->
                auctionService.applyBidPriceUpdate(
                        record.value().auctionId(),
                        record.value().amount(),
                        record.value().bidderId()
                )
        );
    }
}
