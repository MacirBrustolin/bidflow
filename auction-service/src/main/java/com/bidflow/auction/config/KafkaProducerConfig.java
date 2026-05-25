package com.bidflow.auction.config;

import com.bidflow.auction.domain.events.AuctionEvent;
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
import java.util.Map;

@Configuration
@Profile("!integration-test")
public class KafkaProducerConfig {

    @Bean
    ProducerFactory<String, AuctionEvent> auctionEventProducerFactory(KafkaProperties kafkaProperties) {
        final Map<String, Object> config = new HashMap<>(kafkaProperties.buildProducerProperties());
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        config.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        config.put(
                ProducerConfig.INTERCEPTOR_CLASSES_CONFIG,
                CorrelationProducerInterceptor.class.getName()
        );
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    KafkaTemplate<String, AuctionEvent> auctionEventKafkaTemplate(ProducerFactory<String, AuctionEvent> auctionEventProducerFactory) {
        return new KafkaTemplate<>(auctionEventProducerFactory);
    }
}
