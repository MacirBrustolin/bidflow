package com.bidflow.bid.infrastructure.config;

import com.bidflow.bid.infrastructure.messaging.BidPlacedEvent;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;

@Configuration
@Profile("!integration-test")
public class KafkaProducerConfig {

    @Bean
    ProducerFactory<String, BidPlacedEvent> bidEventProducerFactory(KafkaProperties kafkaProperties) {
        var config = new HashMap<>(kafkaProperties.buildProducerProperties());
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        config.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    KafkaTemplate<String, BidPlacedEvent> bidEventKafkaTemplate(
            ProducerFactory<String, BidPlacedEvent> bidEventProducerFactory
    ) {
        return new KafkaTemplate<>(bidEventProducerFactory);
    }
}
