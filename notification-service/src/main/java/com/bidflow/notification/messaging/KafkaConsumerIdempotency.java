package com.bidflow.notification.messaging;

import com.bidflow.notification.domain.KafkaProcessedMessage;
import com.bidflow.notification.repository.KafkaProcessedMessageRepository;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KafkaConsumerIdempotency {

    private final KafkaProcessedMessageRepository repository;

    public KafkaConsumerIdempotency(KafkaProcessedMessageRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void processOnce(String consumerGroup, ConsumerRecordMetadata record, Runnable handler) {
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
