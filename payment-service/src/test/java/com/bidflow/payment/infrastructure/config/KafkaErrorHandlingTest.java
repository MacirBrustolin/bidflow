package com.bidflow.payment.infrastructure.config;

import com.bidflow.payment.infrastructure.messaging.AuctionOrderCreatedEvent;
import com.bidflow.payment.infrastructure.messaging.KafkaConsumerIdempotency;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.test.annotation.DirtiesContext;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Uma mensagem com problema não pode parar a fila: ela vai para a DLT e a próxima é processada.
 * Usa a configuração Kafka real do serviço, com um Kafka em memória e um listener de teste.
 */
@SpringBootTest(classes = KafkaErrorHandlingTest.TestConfig.class, properties = {
        "spring.cloud.config.enabled=false",
        "spring.config.import=",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "bidflow.kafka.listener.retry-interval-ms=50",
        "bidflow.kafka.listener.max-retries=2"
})
@EmbeddedKafka(partitions = 1, topics = {"falha", "falha.DLT", "invalido", "invalido.DLT", "com-id", "rastreado"})
@DirtiesContext
class KafkaErrorHandlingTest {

    private static final UUID BROKEN = UUID.randomUUID();

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private TestListener listener;

    @Test
    void quandoOListenerFalha_tentaDeNovo_enviaOriginalParaDlt_eSegueParaAProxima() {
        var next = UUID.randomUUID();
        // campoExtra não existe na classe deste serviço, mas não pode se perder no caminho até a DLT
        var broken = "{\"auctionId\":\"%s\",\"campoExtra\":\"x\"}".formatted(BROKEN);

        send("falha", broken);
        send("falha", "{\"auctionId\":\"%s\"}".formatted(next));

        await().atMost(Duration.ofSeconds(15)).until(() -> listener.received.contains(next));
        assertThat(Collections.frequency(listener.received, BROKEN)).as("1 tentativa + 2 novas").isEqualTo(3);
        assertThat(readOne("falha.DLT").value()).isEqualTo(broken);
    }

    @Test
    void quandoOJsonEInvalido_enviaOriginalParaDlt_eSegueParaAProxima() {
        var next = UUID.randomUUID();

        send("invalido", "{isto não é json");
        send("invalido", "{\"auctionId\":\"%s\"}".formatted(next));

        await().atMost(Duration.ofSeconds(15)).until(() -> listener.received.contains(next));
        assertThat(readOne("invalido.DLT").value()).isEqualTo("{isto não é json");
    }

    @Test
    void oIdDoEventoChegaAoListenerComoTexto() {
        var record = new ProducerRecord<>("com-id", "chave", "{\"auctionId\":\"%s\"}".formatted(UUID.randomUUID()));
        record.headers().add("event-id", "abc-123".getBytes(StandardCharsets.UTF_8));

        send(record);

        await().atMost(Duration.ofSeconds(15)).until(() -> listener.eventIds.contains("abc-123"));
    }

    @Test
    void oIdDeCorrelacaoApareceNosLogsDoListener() {
        var record = new ProducerRecord<>("rastreado", "chave", "{\"auctionId\":\"%s\"}".formatted(UUID.randomUUID()));
        record.headers().add("X-Correlation-Id", "requisicao-1".getBytes(StandardCharsets.UTF_8));

        send(record);

        await().atMost(Duration.ofSeconds(15)).until(() -> listener.correlationIds.contains("requisicao-1"));
    }

    private void send(String topic, String value) {
        send(new ProducerRecord<>(topic, "chave", value));
    }

    private void send(ProducerRecord<String, String> record) {
        var factory = new DefaultKafkaProducerFactory<>(
                KafkaTestUtils.producerProps(broker), new StringSerializer(), new StringSerializer());
        try (var producer = factory.createProducer()) {
            producer.send(record);
        } finally {
            factory.destroy();
        }
    }

    private ConsumerRecord<String, String> readOne(String topic) {
        var props = KafkaTestUtils.consumerProps("teste-" + topic, "false", broker);
        props.put("auto.offset.reset", "earliest");
        try (var consumer = new DefaultKafkaConsumerFactory<>(
                props, new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            broker.consumeFromAnEmbeddedTopic(consumer, topic);
            return KafkaTestUtils.getSingleRecord(consumer, topic, Duration.ofSeconds(10));
        }
    }

    @Configuration
    @ImportAutoConfiguration(KafkaAutoConfiguration.class)
    @Import({KafkaConsumerConfig.class, KafkaListenerErrorHandlerConfig.class})
    static class TestConfig {

        @Bean
        TestListener testListener() {
            return new TestListener();
        }
    }

    static class TestListener {

        final List<UUID> received = new CopyOnWriteArrayList<>();
        final List<String> eventIds = new CopyOnWriteArrayList<>();
        final List<String> correlationIds = new CopyOnWriteArrayList<>();

        @KafkaListener(topics = {"falha", "invalido", "com-id", "rastreado"}, groupId = "teste")
        void on(
                @Header(name = KafkaConsumerIdempotency.EVENT_ID_HEADER, required = false) String eventId,
                @Payload AuctionOrderCreatedEvent event
        ) {
            if (eventId != null) {
                eventIds.add(eventId);
            }
            if (MDC.get("correlationId") != null) {
                correlationIds.add(MDC.get("correlationId"));
            }
            received.add(event.auctionId());
            if (BROKEN.equals(event.auctionId())) {
                throw new IllegalStateException("falha de propósito");
            }
        }
    }
}
