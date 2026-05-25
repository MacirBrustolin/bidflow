package com.bidflow.auction.messaging;

import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.entity.AuctionOrder;
import com.bidflow.auction.domain.enums.AuctionEventType;
import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.service.OutboxService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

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
        publish(auction, eventType, null, null);
    }

    public void publish(Auction auction, AuctionEventType eventType, String winningBidderUsername, UUID orderId) {
        final AuctionEvent event = new AuctionEvent(
                eventType,
                auction.getId(),
                auction.getSellerId(),
                auction.getSellerUsername(),
                auction.getTitle(),
                auction.getStatus().name(),
                auction.getCurrentPrice(),
                auction.getLeadingBidderId(),
                auction.getWinningBidderId(),
                auction.getWinningBidId(),
                winningBidderUsername,
                auction.getReserveMet(),
                orderId,
                Instant.now(),
                auction.getEndsAt()
        );
        outboxService.enqueue(topic, auction.getId().toString(), event);
    }

    public void publishOrderCreated(AuctionOrder order) {
        final AuctionEvent event = new AuctionEvent(
                AuctionEventType.ORDER_CREATED,
                order.getAuctionId(),
                order.getSellerId(),
                order.getSellerUsername(),
                null,
                "ORDER",
                order.getAmount(),
                null,
                order.getBuyerId(),
                null,
                order.getBuyerUsername(),
                null,
                order.getId(),
                Instant.now(),
                null
        );
        outboxService.enqueue(topic, order.getAuctionId().toString(), event);
    }
}
