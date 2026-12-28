package com.bidflow.payment.infrastructure.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Usa um Postgres real, com as migrations do serviço. */
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.config.import="})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(KafkaConsumerIdempotency.class)
// Sem a transação do teste, para que cada chamada confirme a sua, como em produção
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Testcontainers(disabledWithoutDocker = true)
class KafkaConsumerIdempotencyTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private KafkaConsumerIdempotency idempotency;

    private final AtomicInteger executions = new AtomicInteger();

    @Test
    void mesmoEventoEmOutraPosicaoDoTopico_eProcessadoUmaVez() {
        var eventId = UUID.randomUUID().toString();

        idempotency.processOnce("grupo", eventId, position(10), executions::incrementAndGet);
        idempotency.processOnce("grupo", eventId, position(11), executions::incrementAndGet);

        assertThat(executions).hasValue(1);
    }

    @Test
    void cadaGrupoProcessaOEventoUmaVez() {
        var eventId = UUID.randomUUID().toString();

        idempotency.processOnce("grupo-a", eventId, position(20), executions::incrementAndGet);
        idempotency.processOnce("grupo-b", eventId, position(20), executions::incrementAndGet);

        assertThat(executions).hasValue(2);
    }

    @Test
    void eventoSemId_usaAPosicaoNoTopico() {
        idempotency.processOnce("grupo", null, position(30), executions::incrementAndGet);
        idempotency.processOnce("grupo", null, position(30), executions::incrementAndGet);
        idempotency.processOnce("grupo", null, position(31), executions::incrementAndGet);

        assertThat(executions).hasValue(2);
    }

    @Test
    void seOProcessamentoFalha_oEventoPodeSerProcessadoDeNovo() {
        var eventId = UUID.randomUUID().toString();

        assertThatThrownBy(() -> idempotency.processOnce("grupo", eventId, position(40), () -> {
            throw new IllegalStateException("falha de propósito");
        })).isInstanceOf(IllegalStateException.class);
        idempotency.processOnce("grupo", eventId, position(40), executions::incrementAndGet);

        assertThat(executions).hasValue(1);
    }

    private static ConsumerRecordMetadata position(long offset) {
        var metadata = mock(ConsumerRecordMetadata.class);
        when(metadata.topic()).thenReturn("topico");
        when(metadata.partition()).thenReturn(0);
        when(metadata.offset()).thenReturn(offset);
        return metadata;
    }
}
