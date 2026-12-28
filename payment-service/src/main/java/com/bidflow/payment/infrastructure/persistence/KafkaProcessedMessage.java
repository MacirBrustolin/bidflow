package com.bidflow.payment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "kafka_processed_messages",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_kafka_processed_event",
                columnNames = {"consumer_group", "event_id"}
        )
)
public class KafkaProcessedMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "consumer_group", nullable = false)
    private String consumerGroup;

    @Column(name = "event_id", nullable = false)
    private String eventId;

    // A posição no tópico fica só para investigação
    @Column(nullable = false)
    private String topic;

    @Column(name = "topic_partition", nullable = false)
    private int topicPartition;

    @Column(name = "record_offset", nullable = false)
    private long recordOffset;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt = Instant.now();

    protected KafkaProcessedMessage() {
    }

    public KafkaProcessedMessage(String consumerGroup, String eventId, String topic, int topicPartition, long recordOffset) {
        this.consumerGroup = consumerGroup;
        this.eventId = eventId;
        this.topic = topic;
        this.topicPartition = topicPartition;
        this.recordOffset = recordOffset;
    }
}
