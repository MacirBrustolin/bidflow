package com.bidflow.auction.messaging;

import com.bidflow.auction.domain.Auction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class AuctionEventPublisher {

    private final KafkaTemplate<String, AuctionEvent> kafkaTemplate;
    private final String topic;

    public AuctionEventPublisher(
            KafkaTemplate<String, AuctionEvent> kafkaTemplate,
            @Value("${bidflow.kafka.topics.auction-events}") String topic
    ) {
        this.kafkaTemplate = kafkaTemplate;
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
                Instant.now()
        );
        kafkaTemplate.send(topic, auction.getId().toString(), event);
    }
}
