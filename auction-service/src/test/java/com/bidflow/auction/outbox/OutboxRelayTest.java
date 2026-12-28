package com.bidflow.auction.outbox;

import com.bidflow.auction.domain.entity.OutboxMessage;
import com.bidflow.auction.domain.events.AuctionEvent;
import com.bidflow.auction.repository.OutboxRepository;
import com.bidflow.auction.service.OutboxService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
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
        var message = new OutboxMessage("topico", "chave", AuctionEvent.class.getName(), "{}", null);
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
    void oIdDaRequisicaoChegaAoEvento_mesmoPublicadoPorOutraThread() {
        var saved = ArgumentCaptor.forClass(OutboxMessage.class);
        MDC.put("correlationId", "requisicao-1");
        new OutboxService(repository, JsonMapper.builder().findAndAddModules().build())
                .enqueue("topico", "chave", event());
        // A requisição HTTP terminou. O relay roda depois, em uma tarefa agendada, sem esse contexto.
        MDC.clear();
        verify(repository).save(saved.capture());
        ReflectionTestUtils.setField(saved.getValue(), "id", UUID.randomUUID());
        when(repository.tryLock(OutboxRelay.RELAY_LOCK_ID)).thenReturn(true);
        when(repository.findTop50ByPublishedAtIsNullOrderByPositionAsc()).thenReturn(List.of(saved.getValue()));
        when(kafkaTemplate.send(sent.capture())).thenReturn(CompletableFuture.completedFuture(null));

        new OutboxRelay(repository, kafkaTemplate, JsonMapper.builder().findAndAddModules().build(),
                new SimpleMeterRegistry(), 1000).publishPending();

        var header = sent.getValue().headers().lastHeader("X-Correlation-Id");
        assertThat(header).isNotNull();
        assertThat(new String(header.value())).isEqualTo("requisicao-1");
        assertThat(MDC.get("correlationId")).as("não vaza para a próxima tarefa").isNull();
    }

    @Test
    void quandoOutraReplicaTemATrava_naoPublicaNada() {
        when(repository.tryLock(OutboxRelay.RELAY_LOCK_ID)).thenReturn(false);

        new OutboxRelay(repository, kafkaTemplate, JsonMapper.builder().build(), new SimpleMeterRegistry(), 1000)
                .publishPending();

        verifyNoInteractions(kafkaTemplate);
    }

    private static AuctionEvent event() {
        try {
            return JsonMapper.builder().build().readValue("{}", AuctionEvent.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private List<UUID> sentIds() {
        return sent.getAllValues().stream()
                .map(record -> UUID.fromString(new String(record.headers().lastHeader("event-id").value())))
                .toList();
    }

    private static OutboxMessage message(String key) {
        var message = new OutboxMessage("topico", key, AuctionEvent.class.getName(), "{}", null);
        ReflectionTestUtils.setField(message, "id", UUID.randomUUID());
        return message;
    }
}
