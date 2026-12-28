package com.bidflow.payment.infrastructure.messaging;

import com.bidflow.payment.infrastructure.persistence.KafkaProcessedMessage;
import com.bidflow.payment.infrastructure.persistence.KafkaProcessedMessageRepository;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KafkaConsumerIdempotency {

    public static final String EVENT_ID_HEADER = "event-id";

    private final KafkaProcessedMessageRepository repository;

    public KafkaConsumerIdempotency(KafkaProcessedMessageRepository repository) {
        this.repository = repository;
    }

    /**
     * Executa o handler uma vez por evento e grupo. O registro e as mudanças do handler no banco são
     * confirmados na mesma transação: ou os dois acontecem, ou nenhum.
     *
     * @param eventId cabeçalho {@value #EVENT_ID_HEADER}, ou null em mensagens que não vieram do outbox
     */
    @Transactional
    public void processOnce(String consumerGroup, String eventId, ConsumerRecordMetadata metadata, Runnable handler) {
        var id = eventId != null
                ? eventId
                : metadata.topic() + "-" + metadata.partition() + "-" + metadata.offset();
        if (repository.existsByConsumerGroupAndEventId(consumerGroup, id)) {
            return;
        }
        handler.run();
        repository.save(new KafkaProcessedMessage(
                consumerGroup,
                id,
                metadata.topic(),
                metadata.partition(),
                metadata.offset()
        ));
    }
}
