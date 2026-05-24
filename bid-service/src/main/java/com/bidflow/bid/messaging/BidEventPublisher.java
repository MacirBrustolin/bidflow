package com.bidflow.bid.messaging;

import com.bidflow.bid.domain.Bid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class BidEventPublisher {

    private final KafkaTemplate<String, BidPlacedEvent> kafkaTemplate;
    private final String topic;

    public BidEventPublisher(
            KafkaTemplate<String, BidPlacedEvent> kafkaTemplate,
            @Value("${bidflow.kafka.topics.bid-events}") String topic
    ) {
        this.kafkaTemplate = kafkaTemplate;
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
        kafkaTemplate.send(topic, bid.getAuctionId().toString(), event);
    }
}
