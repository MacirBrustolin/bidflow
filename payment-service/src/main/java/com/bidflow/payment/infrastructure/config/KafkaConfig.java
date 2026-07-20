package com.bidflow.payment.infrastructure.config;

import com.bidflow.payment.infrastructure.messaging.AuctionOrderCreatedEvent;
import com.bidflow.payment.infrastructure.messaging.PaymentEvent;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;

@Configuration
public class KafkaConfig {

    @Bean
    ConsumerFactory<String, AuctionOrderCreatedEvent> auctionEventConsumerFactory(KafkaProperties kafkaProperties) {
        var config = new HashMap<>(kafkaProperties.buildConsumerProperties());
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        var jsonDeserializer = new JsonDeserializer<>(AuctionOrderCreatedEvent.class, false);
        jsonDeserializer.addTrustedPackages(
                "com.bidflow.payment.infrastructure.messaging",
                "com.bidflow.auction.domain.events",
                "com.bidflow.auction.messaging"
        );
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(), jsonDeserializer);
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, AuctionOrderCreatedEvent> auctionEventKafkaListenerContainerFactory(
            ConsumerFactory<String, AuctionOrderCreatedEvent> auctionEventConsumerFactory,
            DefaultErrorHandler kafkaListenerErrorHandler
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, AuctionOrderCreatedEvent>();
        factory.setConsumerFactory(auctionEventConsumerFactory);
        factory.setCommonErrorHandler(kafkaListenerErrorHandler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }

    @Bean
    ProducerFactory<String, PaymentEvent> paymentEventProducerFactory(KafkaProperties kafkaProperties) {
        var config = new HashMap<>(kafkaProperties.buildProducerProperties());
        var serializer = new JsonSerializer<PaymentEvent>();
        serializer.setAddTypeInfo(false);
        return new DefaultKafkaProducerFactory<>(config, new org.apache.kafka.common.serialization.StringSerializer(), serializer);
    }

    @Bean
    KafkaTemplate<String, PaymentEvent> paymentEventKafkaTemplate(
            ProducerFactory<String, PaymentEvent> paymentEventProducerFactory
    ) {
        return new KafkaTemplate<>(paymentEventProducerFactory);
    }
}
