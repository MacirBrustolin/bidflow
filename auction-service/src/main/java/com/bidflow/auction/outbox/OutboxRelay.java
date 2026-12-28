package com.bidflow.auction.outbox;

import com.bidflow.auction.config.CorrelationIdFilter;
import com.bidflow.auction.domain.entity.OutboxMessage;
import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.repository.OutboxRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxRelay {

    public static final String EVENT_ID_HEADER = "event-id";

    /** Número escolhido por nós. Só precisa ser o mesmo em todas as réplicas e único neste banco. */
    static final long RELAY_LOCK_ID = 1;

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, AuctionEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final long sendTimeoutMs;

    public OutboxRelay(
            OutboxRepository outboxRepository,
            KafkaTemplate<String, AuctionEvent> kafkaTemplate,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry,
            @Value("${bidflow.outbox.send-timeout-ms:10000}") long sendTimeoutMs
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    @Scheduled(fixedDelayString = "${bidflow.outbox.poll-interval-ms:2000}")
    @Transactional
    public void publishPending() {
        if (!outboxRepository.tryLock(RELAY_LOCK_ID)) {
            // Outra réplica está publicando. Duas ao mesmo tempo repetiriam eventos e misturariam a ordem.
            return;
        }
        final Set<String> blockedKeys = new HashSet<>();
        final List<OutboxMessage> pending = outboxRepository.findTop50ByPublishedAtIsNullOrderByPositionAsc();
        for (final OutboxMessage message : pending) {
            if (blockedKeys.contains(message.getMessageKey())) {
                // Um evento anterior desta chave falhou. Este espera, para não passar na frente.
                continue;
            }
            MDC.put(CorrelationIdFilter.MDC_KEY, message.getCorrelationId());
            try {
                if (!AuctionEvent.class.getName().equals(message.getPayloadType())) {
                    log.warn("Skipping unknown outbox payload type {}", message.getPayloadType());
                    message.markPublished();
                    continue;
                }
                final AuctionEvent event = objectMapper.readValue(message.getPayload(), AuctionEvent.class);
                final ProducerRecord<String, AuctionEvent> record = new ProducerRecord<>(message.getTopic(), message.getMessageKey(), event);
                // O id da linha não muda se o envio se repetir, e é por ele que o consumidor reconhece a repetição
                record.headers().add(EVENT_ID_HEADER, message.getId().toString().getBytes(StandardCharsets.UTF_8));
                if (message.getCorrelationId() != null) {
                    record.headers().add(CorrelationIdFilter.HEADER, message.getCorrelationId().getBytes(StandardCharsets.UTF_8));
                }
                kafkaTemplate.send(record).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
                message.markPublished();
                log.info("Published event {} to {}", message.getId(), message.getTopic());
                meterRegistry.counter("bidflow.outbox.publish", "result", "success").increment();
            } catch (Exception ex) {
                blockedKeys.add(message.getMessageKey());
                meterRegistry.counter("bidflow.outbox.publish", "result", "failure").increment();
                log.error("Failed to publish outbox message {}", message.getId(), ex);
            } finally {
                MDC.remove(CorrelationIdFilter.MDC_KEY);
            }
        }
    }
}
