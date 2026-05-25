package com.bidflow.auction.outbox;

import com.bidflow.auction.domain.entity.OutboxMessage;
import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.repository.OutboxRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, AuctionEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OutboxRelay(
            OutboxRepository outboxRepository,
            KafkaTemplate<String, AuctionEvent> kafkaTemplate,
            ObjectMapper objectMapper
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${bidflow.outbox.poll-interval-ms:2000}")
    @Transactional
    public void publishPending() {
        final List<OutboxMessage> pending = outboxRepository.findTop50ByPublishedAtIsNullOrderByCreatedAtAsc();
        for (final OutboxMessage message : pending) {
            try {
                if (!AuctionEvent.class.getName().equals(message.getPayloadType())) {
                    log.warn("Skipping unknown outbox payload type {}", message.getPayloadType());
                    message.markPublished();
                    continue;
                }
                final AuctionEvent event = objectMapper.readValue(message.getPayload(), AuctionEvent.class);
                kafkaTemplate.send(message.getTopic(), message.getMessageKey(), event);
                message.markPublished();
            } catch (Exception ex) {
                log.error("Failed to publish outbox message {}", message.getId(), ex);
            }
        }
    }
}
