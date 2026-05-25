package com.bidflow.auction.messaging;

import com.bidflow.auction.domain.events.BidPlacedEvent;
import com.bidflow.auction.service.AuctionService;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@Profile("!integration-test")
public class BidEventListener {

    private final AuctionService auctionService;

    public BidEventListener(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @KafkaListener(
            topics = "${bidflow.kafka.topics.bid-events}",
            groupId = "auction-service",
            containerFactory = "bidEventKafkaListenerContainerFactory"
    )
    public void onBidPlaced(BidPlacedEvent event) {
        auctionService.applyBidPriceUpdate(event.auctionId(), event.amount(), event.bidderId());
    }
}
