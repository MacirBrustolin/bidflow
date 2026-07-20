package com.bidflow.auction.config;

import com.bidflow.auction.domain.events.BidPlacedEvent;
import com.bidflow.auction.messaging.PaymentEvent;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import java.util.HashMap;
import java.util.Map;

@Configuration
@Profile("!integration-test")
public class KafkaConsumerConfig {

    @Bean
    ConsumerFactory<String, BidPlacedEvent> bidEventConsumerFactory(KafkaProperties kafkaProperties) {
        final Map<String, Object> config = new HashMap<>(kafkaProperties.buildConsumerProperties());
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        final JsonDeserializer<BidPlacedEvent> jsonDeserializer = new JsonDeserializer<>(BidPlacedEvent.class, false);
        jsonDeserializer.addTrustedPackages("com.bidflow.auction.messaging", "com.bidflow.bid.messaging");
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(), jsonDeserializer);
    }

    @Bean
    ConsumerFactory<String, PaymentEvent> paymentEventConsumerFactory(KafkaProperties kafkaProperties) {
        final Map<String, Object> config = new HashMap<>(kafkaProperties.buildConsumerProperties());
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        final JsonDeserializer<PaymentEvent> jsonDeserializer = new JsonDeserializer<>(PaymentEvent.class, false);
        jsonDeserializer.addTrustedPackages(
                "com.bidflow.auction.messaging",
                "com.bidflow.payment.infrastructure.messaging"
        );
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(), jsonDeserializer);
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, PaymentEvent> paymentEventKafkaListenerContainerFactory(
            ConsumerFactory<String, PaymentEvent> paymentEventConsumerFactory,
            DefaultErrorHandler kafkaListenerErrorHandler
    ) {
        final ConcurrentKafkaListenerContainerFactory<String, PaymentEvent> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(paymentEventConsumerFactory);
        factory.setRecordInterceptor(KafkaCorrelation.consumerInterceptor());
        factory.setCommonErrorHandler(kafkaListenerErrorHandler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, BidPlacedEvent> bidEventKafkaListenerContainerFactory(
            ConsumerFactory<String, BidPlacedEvent> bidEventConsumerFactory,
            DefaultErrorHandler kafkaListenerErrorHandler
    ) {
        final ConcurrentKafkaListenerContainerFactory<String, BidPlacedEvent> factory =
                new ConcurrentKafkaListenerContainerFactory<>();

        factory.setConsumerFactory(bidEventConsumerFactory);
        factory.setRecordInterceptor(KafkaCorrelation.consumerInterceptor());
        factory.setCommonErrorHandler(kafkaListenerErrorHandler);

        factory.getContainerProperties().setShutdownTimeout(30_000);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);

        return factory;
    }
}
