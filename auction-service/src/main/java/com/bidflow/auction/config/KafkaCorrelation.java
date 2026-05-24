package com.bidflow.auction.config;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerInterceptor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.MDC;
import org.springframework.kafka.listener.RecordInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class KafkaCorrelation {

    public static final String HEADER = CorrelationIdFilter.HEADER;

    private KafkaCorrelation() {
    }

    public static <K, V> ProducerInterceptor<K, V> producerInterceptor() {
        return new ProducerInterceptor<>() {
            @Override
            public ProducerRecord<K, V> onSend(ProducerRecord<K, V> record) {
                var correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                if (correlationId != null && record.headers().lastHeader(HEADER) == null) {
                    record.headers().add(new RecordHeader(HEADER, correlationId.getBytes(StandardCharsets.UTF_8)));
                }
                return record;
            }

            @Override
            public void onAcknowledgement(RecordMetadata metadata, Exception exception) {
            }

            @Override
            public void close() {
            }

            @Override
            public void configure(Map<String, ?> configs) {
            }
        };
    }

    public static <K, V> RecordInterceptor<K, V> consumerInterceptor() {
        return new RecordInterceptor<>() {
            @Override
            public ConsumerRecord<K, V> intercept(ConsumerRecord<K, V> record, Consumer<K, V> consumer) {
                var header = record.headers().lastHeader(HEADER);
                if (header != null) {
                    MDC.put(CorrelationIdFilter.MDC_KEY, new String(header.value(), StandardCharsets.UTF_8));
                }
                return record;
            }

            @Override
            public void afterRecord(ConsumerRecord<K, V> record, Consumer<K, V> consumer) {
                MDC.remove(CorrelationIdFilter.MDC_KEY);
            }
        };
    }
}
