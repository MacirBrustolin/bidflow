package com.bidflow.bid.infrastructure.messaging;

import com.bidflow.bid.infrastructure.persistence.OutboxRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

@Component
public class OutboxMetrics {

    private final OutboxRepository outboxRepository;
    private final MeterRegistry meterRegistry;

    public OutboxMetrics(OutboxRepository outboxRepository, MeterRegistry meterRegistry) {
        this.outboxRepository = outboxRepository;
        this.meterRegistry = meterRegistry;
    }

    @PostConstruct
    void registerGauges() {
        Gauge.builder("bidflow.outbox.pending", outboxRepository, OutboxRepository::countByPublishedAtIsNull)
                .description("Unpublished outbox messages awaiting relay to Kafka")
                .register(meterRegistry);
    }
}
