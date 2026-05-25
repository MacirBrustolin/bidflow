package com.bidflow.auction.config;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerInterceptor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.jspecify.annotations.NonNull;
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
            public ProducerRecord<K, V> onSend(ProducerRecord<K, V> producerRecord) {
                final String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                if (correlationId != null && producerRecord.headers().lastHeader(HEADER) == null) {
                    producerRecord.headers().add(new RecordHeader(HEADER, correlationId.getBytes(StandardCharsets.UTF_8)));
                }
                return producerRecord;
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
            public ConsumerRecord<K, V> intercept(@NonNull ConsumerRecord<K, V> consumerRecord, @NonNull Consumer<K, V> consumer) {
                final Header header = consumerRecord.headers().lastHeader(HEADER);
                if (header != null) {
                    MDC.put(CorrelationIdFilter.MDC_KEY, new String(header.value(), StandardCharsets.UTF_8));
                }
                return consumerRecord;
            }

            @Override
            public void afterRecord(@NonNull ConsumerRecord<K, V> consumerRecord, @NonNull Consumer<K, V> consumer) {
                MDC.remove(CorrelationIdFilter.MDC_KEY);
            }
        };
    }
}
