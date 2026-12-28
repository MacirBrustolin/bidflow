package com.bidflow.auction.repository;

import com.bidflow.auction.domain.entity.KafkaProcessedMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface KafkaProcessedMessageRepository extends JpaRepository<KafkaProcessedMessage, UUID> {

    boolean existsByConsumerGroupAndEventId(String consumerGroup, String eventId);
}
