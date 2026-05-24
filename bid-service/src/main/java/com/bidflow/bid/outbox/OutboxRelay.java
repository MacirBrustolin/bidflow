package com.bidflow.bid.outbox;

import com.bidflow.bid.messaging.BidPlacedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, BidPlacedEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OutboxRelay(
            OutboxRepository outboxRepository,
            KafkaTemplate<String, BidPlacedEvent> kafkaTemplate,
            ObjectMapper objectMapper
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${bidflow.outbox.poll-interval-ms:2000}")
    @Transactional
    public void publishPending() {
        var pending = outboxRepository.findTop50ByPublishedAtIsNullOrderByCreatedAtAsc();
        for (var message : pending) {
            try {
                if (!BidPlacedEvent.class.getName().equals(message.getPayloadType())) {
                    log.warn("Skipping unknown outbox payload type {}", message.getPayloadType());
                    message.markPublished();
                    continue;
                }
                var event = objectMapper.readValue(message.getPayload(), BidPlacedEvent.class);
                kafkaTemplate.send(message.getTopic(), message.getMessageKey(), event);
                message.markPublished();
            } catch (Exception ex) {
                log.error("Failed to publish outbox message {}", message.getId(), ex);
            }
        }
    }
}
