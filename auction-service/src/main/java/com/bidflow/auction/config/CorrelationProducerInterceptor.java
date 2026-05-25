package com.bidflow.auction.config;

import org.apache.kafka.clients.producer.ProducerInterceptor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;

import java.util.Map;

public class CorrelationProducerInterceptor<K, V> implements ProducerInterceptor<K, V> {

    private final ProducerInterceptor<K, V> delegate = KafkaCorrelation.producerInterceptor();

    @Override
    public ProducerRecord<K, V> onSend(ProducerRecord<K, V> producerRecord) {
        return delegate.onSend(producerRecord);
    }

    @Override
    public void onAcknowledgement(RecordMetadata metadata, Exception exception) {
        delegate.onAcknowledgement(metadata, exception);
    }

    @Override
    public void close() {
        delegate.close();
    }

    @Override
    public void configure(Map<String, ?> configs) {
        delegate.configure(configs);
    }
}
