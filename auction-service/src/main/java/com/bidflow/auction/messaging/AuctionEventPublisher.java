package com.bidflow.auction.messaging;

import com.bidflow.auction.domain.Auction;
import com.bidflow.auction.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class AuctionEventPublisher {

    private final OutboxService outboxService;
    private final String topic;

    public AuctionEventPublisher(
            OutboxService outboxService,
            @Value("${bidflow.kafka.topics.auction-events}") String topic
    ) {
        this.outboxService = outboxService;
        this.topic = topic;
    }

    public void publish(Auction auction, AuctionEventType eventType) {
        var event = new AuctionEvent(
                eventType,
                auction.getId(),
                auction.getSellerId(),
                auction.getTitle(),
                auction.getStatus().name(),
                auction.getCurrentPrice(),
                auction.getLeadingBidderId(),
                auction.getWinningBidderId(),
                auction.getWinningBidId(),
                Instant.now()
        );
        outboxService.enqueue(topic, auction.getId().toString(), event);
    }
}
