package com.bidflow.payment.infrastructure.messaging;

import com.bidflow.payment.infrastructure.persistence.OutboxMessage;
import com.bidflow.payment.infrastructure.persistence.OutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxService {

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void enqueue(String topic, String messageKey, Object payload) {
        try {
            var payloadType = payload.getClass().getName();
            var json = objectMapper.writeValueAsString(payload);
            outboxRepository.save(new OutboxMessage(topic, messageKey, payloadType, json));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox payload", ex);
        }
    }
}
