package com.bidflow.notification.repository;

import com.bidflow.notification.domain.KafkaProcessedMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface KafkaProcessedMessageRepository extends JpaRepository<KafkaProcessedMessage, UUID> {

    boolean existsByConsumerGroupAndTopicAndTopicPartitionAndRecordOffset(
            String consumerGroup,
            String topic,
            int topicPartition,
            long recordOffset
    );
}
