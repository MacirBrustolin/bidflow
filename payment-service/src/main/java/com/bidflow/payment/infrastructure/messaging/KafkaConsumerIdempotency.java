package com.bidflow.payment.infrastructure.messaging;

import com.bidflow.payment.infrastructure.persistence.KafkaProcessedMessage;
import com.bidflow.payment.infrastructure.persistence.KafkaProcessedMessageRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KafkaConsumerIdempotency {

    private final KafkaProcessedMessageRepository repository;

    public KafkaConsumerIdempotency(KafkaProcessedMessageRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void processOnce(String consumerGroup, ConsumerRecord<?, ?> record, Runnable handler) {
        if (repository.existsByConsumerGroupAndTopicAndTopicPartitionAndRecordOffset(
                consumerGroup,
                record.topic(),
                record.partition(),
                record.offset()
        )) {
            return;
        }
        handler.run();
        repository.save(new KafkaProcessedMessage(
                consumerGroup,
                record.topic(),
                record.partition(),
                record.offset()
        ));
    }
}
