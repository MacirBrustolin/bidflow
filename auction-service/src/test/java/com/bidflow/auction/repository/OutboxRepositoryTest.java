package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.OutboxMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Usa um Postgres real, porque a trava e a posição são dele. */
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.config.import="})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Testcontainers(disabledWithoutDocker = true)
class OutboxRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private OutboxRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void eventosDoMesmoInstante_saemNaOrdemEmQueForamGravados() {
        var sameInstant = Instant.parse("2026-01-01T12:00:00Z");
        var keys = IntStream.range(0, 10).mapToObj(i -> "evento-" + i).toList();
        for (var key : keys) {
            var message = new OutboxMessage("topico", key, "tipo", "{}", null);
            ReflectionTestUtils.setField(message, "createdAt", sameInstant);
            repository.save(message);
        }

        assertThat(repository.findTop50ByPublishedAtIsNullOrderByPositionAsc())
                .extracting(OutboxMessage::getMessageKey)
                .containsExactlyElementsOf(keys);
    }

    @Test
    void aTravaEDeUmaTransacaoPorVez_eELiberadaNoFim() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(repository.tryLock(1)).isTrue();
            assertThat(tryLockInAnotherTransaction()).isFalse();
        });

        assertThat(tryLockInAnotherTransaction()).isTrue();
    }

    /** Em outra thread, para usar outra conexão, como faria outra réplica. */
    private boolean tryLockInAnotherTransaction() {
        return CompletableFuture.supplyAsync(() ->
                new TransactionTemplate(transactionManager).execute(status -> repository.tryLock(1))).join();
    }
}
