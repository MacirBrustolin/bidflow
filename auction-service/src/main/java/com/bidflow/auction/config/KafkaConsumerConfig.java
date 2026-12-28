package com.bidflow.auction.config;

import org.apache.kafka.common.serialization.ByteArrayDeserializer;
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
import org.springframework.kafka.support.converter.ByteArrayJsonMessageConverter;

/**
 * O consumidor lê os bytes como estão no tópico, e o JSON só é convertido ao chamar o listener. Assim:
 * <ul>
 *   <li>um JSON inválido vira um erro do listener, tratado pelo error handler, e não trava a leitura;</li>
 *   <li>a DLT recebe a mensagem original, com os campos que este serviço não conhece.</li>
 * </ul>
 */
@Configuration
@Profile("!integration-test")
public class KafkaConsumerConfig {

    @Bean
    ConsumerFactory<String, byte[]> consumerFactory(KafkaProperties kafkaProperties) {
        return new DefaultKafkaConsumerFactory<>(
                kafkaProperties.buildConsumerProperties(),
                new StringDeserializer(),
                new ByteArrayDeserializer()
        );
    }

    /** Usada por todos os {@code @KafkaListener}, porque tem o nome que o Spring procura por padrão. */
    @Bean
    ConcurrentKafkaListenerContainerFactory<String, byte[]> kafkaListenerContainerFactory(
            ConsumerFactory<String, byte[]> consumerFactory,
            DefaultErrorHandler kafkaListenerErrorHandler
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, byte[]>();
        factory.setConsumerFactory(consumerFactory);
        factory.setRecordMessageConverter(new ByteArrayJsonMessageConverter());
        factory.setRecordInterceptor(KafkaCorrelation.consumerInterceptor());
        factory.setCommonErrorHandler(kafkaListenerErrorHandler);
        factory.getContainerProperties().setShutdownTimeout(30_000);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }
}
