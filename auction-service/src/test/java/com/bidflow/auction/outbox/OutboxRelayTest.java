package com.bidflow.auction.outbox;

import com.bidflow.auction.domain.entity.OutboxMessage;
import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.repository.OutboxRepository;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    @Mock
    private OutboxRepository repository;

    @Mock
    private KafkaTemplate<String, AuctionEvent> kafkaTemplate;

    @Captor
    private ArgumentCaptor<ProducerRecord<String, AuctionEvent>> sent;

    @Test
    void quandoOEnvioSeRepete_oIdDoEventoEOMesmo() {
        var id = UUID.randomUUID();
        var message = new OutboxMessage("topico", "chave", AuctionEvent.class.getName(), "{}");
        ReflectionTestUtils.setField(message, "id", id);
        // Como se o serviço caísse depois de enviar e antes de confirmar no banco: a linha volta como pendente
        when(repository.findTop50ByPublishedAtIsNullOrderByPositionAsc()).thenReturn(List.of(message));
        when(kafkaTemplate.send(sent.capture())).thenReturn(CompletableFuture.completedFuture(null));
        var relay = new OutboxRelay(
                repository, kafkaTemplate, JsonMapper.builder().build(), new SimpleMeterRegistry(), 1000);
        when(repository.tryLock(OutboxRelay.RELAY_LOCK_ID)).thenReturn(true);

        relay.publishPending();
        relay.publishPending();

        verify(kafkaTemplate, times(2)).send(sent.getValue());
        assertThat(sent.getAllValues())
                .extracting(record -> new String(record.headers().lastHeader("event-id").value()))
                .containsExactly(id.toString(), id.toString());
    }

    @Test
    void quandoUmEnvioFalha_osProximosDaMesmaChaveEsperam_eOsDeOutraChaveSeguem() {
        var first = message("leilao-a");
        var second = message("leilao-a");
        var other = message("leilao-b");
        when(repository.findTop50ByPublishedAtIsNullOrderByPositionAsc())
                .thenReturn(List.of(first, second, other))
                .thenReturn(List.of(first, second));
        when(kafkaTemplate.send(sent.capture()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Kafka fora do ar")))
                .thenReturn(CompletableFuture.completedFuture(null));
        var relay = new OutboxRelay(
                repository, kafkaTemplate, JsonMapper.builder().build(), new SimpleMeterRegistry(), 1000);
        when(repository.tryLock(OutboxRelay.RELAY_LOCK_ID)).thenReturn(true);

        relay.publishPending();
        assertThat(sentIds()).containsExactly(first.getId(), other.getId());

        relay.publishPending();
        assertThat(sentIds()).containsExactly(first.getId(), other.getId(), first.getId(), second.getId());
    }

    @Test
    void quandoOutraReplicaTemATrava_naoPublicaNada() {
        when(repository.tryLock(OutboxRelay.RELAY_LOCK_ID)).thenReturn(false);

        new OutboxRelay(repository, kafkaTemplate, JsonMapper.builder().build(), new SimpleMeterRegistry(), 1000)
                .publishPending();

        verifyNoInteractions(kafkaTemplate);
    }

    private List<UUID> sentIds() {
        return sent.getAllValues().stream()
                .map(record -> UUID.fromString(new String(record.headers().lastHeader("event-id").value())))
                .toList();
    }

    private static OutboxMessage message(String key) {
        var message = new OutboxMessage("topico", key, AuctionEvent.class.getName(), "{}");
        ReflectionTestUtils.setField(message, "id", UUID.randomUUID());
        return message;
    }
}
