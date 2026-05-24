package com.bidflow.auction.config;

import com.bidflow.auction.messaging.BidPlacedEvent;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import java.util.HashMap;

@Configuration
public class KafkaConsumerConfig {

    @Bean
    ConsumerFactory<String, BidPlacedEvent> bidEventConsumerFactory(KafkaProperties kafkaProperties) {
        var config = new HashMap<>(kafkaProperties.buildConsumerProperties());
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        var jsonDeserializer = new JsonDeserializer<>(BidPlacedEvent.class, false);
        jsonDeserializer.addTrustedPackages("com.bidflow.auction.messaging", "com.bidflow.bid.messaging");
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(), jsonDeserializer);
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, BidPlacedEvent> bidEventKafkaListenerContainerFactory(
            ConsumerFactory<String, BidPlacedEvent> bidEventConsumerFactory
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, BidPlacedEvent>();
        factory.setConsumerFactory(bidEventConsumerFactory);
        factory.setRecordInterceptor(KafkaCorrelation.consumerInterceptor());
        return factory;
    }
}
