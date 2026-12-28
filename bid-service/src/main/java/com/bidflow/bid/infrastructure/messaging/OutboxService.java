package com.bidflow.bid.infrastructure.messaging;

import com.bidflow.bid.infrastructure.config.CorrelationIdFilter;
import com.bidflow.bid.infrastructure.persistence.OutboxMessage;
import com.bidflow.bid.infrastructure.persistence.OutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OutboxService {

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void enqueue(String topic, String messageKey, String payloadType, Object payload) {
        try {
            var json = objectMapper.writeValueAsString(payload);
            outboxRepository.save(new OutboxMessage(topic, messageKey, payloadType, json, currentCorrelationId()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox payload", ex);
        }
    }

    /**
     * Guardado agora porque quem publica é o relay, em outra thread, onde o contexto desta requisição não existe.
     * Uma tarefa agendada, como encerrar leilões vencidos, não tem id: o evento ganha um novo.
     */
    private static String currentCorrelationId() {
        var correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        return correlationId != null ? correlationId : UUID.randomUUID().toString();
    }
}
