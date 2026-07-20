package com.bidflow.auction.config;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;

@Configuration
@Profile("!integration-test")
public class KafkaListenerErrorHandlerConfig {

    @Bean
    ProducerFactory<String, byte[]> dltProducerFactory(KafkaProperties kafkaProperties) {
        var config = new HashMap<>(kafkaProperties.buildProducerProperties());
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    KafkaTemplate<String, byte[]> dltKafkaTemplate(ProducerFactory<String, byte[]> dltProducerFactory) {
        return new KafkaTemplate<>(dltProducerFactory);
    }

    @Bean
    DefaultErrorHandler kafkaListenerErrorHandler(
            KafkaTemplate<String, byte[]> dltKafkaTemplate,
            @Value("${bidflow.kafka.dlt.suffix:.DLT}") String dltSuffix,
            @Value("${bidflow.kafka.listener.retry-interval-ms:1000}") long retryIntervalMs,
            @Value("${bidflow.kafka.listener.max-retries:5}") long maxRetries
    ) {
        var recoverer = new DeadLetterPublishingRecoverer(
                dltKafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + dltSuffix, record.partition())
        );
        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(retryIntervalMs, maxRetries));
        handler.setCommitRecovered(true);
        return handler;
    }
}
