package com.bidflow.payment.infrastructure.config;

import com.bidflow.payment.infrastructure.messaging.PaymentEvent;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;

@Configuration
public class KafkaProducerConfig {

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
