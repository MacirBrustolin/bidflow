package com.bidflow.payment.infrastructure.config;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.listener.RecordInterceptor;

import java.nio.charset.StandardCharsets;

/** Faz com os eventos o que o {@link CorrelationIdFilter} faz com as requisições: põe o id em todas as linhas de log. */
public class CorrelationRecordInterceptor implements RecordInterceptor<String, byte[]> {

    private static final Logger log = LoggerFactory.getLogger(CorrelationRecordInterceptor.class);

    @Override
    public ConsumerRecord<String, byte[]> intercept(
            ConsumerRecord<String, byte[]> record,
            Consumer<String, byte[]> consumer
    ) {
        var header = record.headers().lastHeader(CorrelationIdFilter.HEADER);
        if (header != null) {
            MDC.put(CorrelationIdFilter.MDC_KEY, new String(header.value(), StandardCharsets.UTF_8));
        }
        log.info("Received event from {}-{}@{}", record.topic(), record.partition(), record.offset());
        return record;
    }

    @Override
    public void afterRecord(ConsumerRecord<String, byte[]> record, Consumer<String, byte[]> consumer) {
        // A thread é reaproveitada: sem isto, o próximo evento apareceria com o id deste
        MDC.remove(CorrelationIdFilter.MDC_KEY);
    }
}
