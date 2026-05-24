package com.bidflow.bid.messaging;

import com.bidflow.bid.domain.Bid;
import com.bidflow.bid.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class BidEventPublisher {

    private final OutboxService outboxService;
    private final String topic;

    public BidEventPublisher(
            OutboxService outboxService,
            @Value("${bidflow.kafka.topics.bid-events}") String topic
    ) {
        this.outboxService = outboxService;
        this.topic = topic;
    }

    public void publish(Bid bid) {
        var event = new BidPlacedEvent(
                bid.getId(),
                bid.getAuctionId(),
                bid.getBidderId(),
                bid.getAmount(),
                bid.getPlacedAt()
        );
        outboxService.enqueue(topic, bid.getAuctionId().toString(), event);
    }
}
