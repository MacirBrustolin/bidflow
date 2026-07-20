package com.bidflow.notification.config;

import com.bidflow.notification.messaging.AuctionEvent;
import com.bidflow.notification.messaging.BidPlacedEvent;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import java.util.HashMap;

@Configuration
public class KafkaConsumerConfig {

    @Bean
    ConsumerFactory<String, BidPlacedEvent> bidConsumerFactory(KafkaProperties kafkaProperties) {
        return consumerFactory(kafkaProperties, BidPlacedEvent.class);
    }

    @Bean
    ConsumerFactory<String, AuctionEvent> auctionConsumerFactory(KafkaProperties kafkaProperties) {
        return consumerFactory(kafkaProperties, AuctionEvent.class);
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, BidPlacedEvent> bidKafkaListenerContainerFactory(
            ConsumerFactory<String, BidPlacedEvent> bidConsumerFactory,
            DefaultErrorHandler kafkaListenerErrorHandler
    ) {
        return listenerFactory(bidConsumerFactory, kafkaListenerErrorHandler);
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, AuctionEvent> auctionKafkaListenerContainerFactory(
            ConsumerFactory<String, AuctionEvent> auctionConsumerFactory,
            DefaultErrorHandler kafkaListenerErrorHandler
    ) {
        return listenerFactory(auctionConsumerFactory, kafkaListenerErrorHandler);
    }

    private static <T> ConsumerFactory<String, T> consumerFactory(KafkaProperties kafkaProperties, Class<T> type) {
        var config = new HashMap<>(kafkaProperties.buildConsumerProperties());
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        var jsonDeserializer = new JsonDeserializer<>(type, false);
        jsonDeserializer.addTrustedPackages(
                "com.bidflow.notification.messaging",
                "com.bidflow.auction.messaging",
                "com.bidflow.bid.messaging"
        );
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(), jsonDeserializer);
    }

    private static <T> ConcurrentKafkaListenerContainerFactory<String, T> listenerFactory(
            ConsumerFactory<String, T> consumerFactory,
            DefaultErrorHandler kafkaListenerErrorHandler
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, T>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(kafkaListenerErrorHandler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }
}
