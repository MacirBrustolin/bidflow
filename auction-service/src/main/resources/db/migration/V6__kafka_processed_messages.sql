CREATE TABLE kafka_processed_messages (
    id              UUID PRIMARY KEY,
    consumer_group  VARCHAR(255) NOT NULL,
    topic           VARCHAR(255) NOT NULL,
    topic_partition INT NOT NULL,
    record_offset   BIGINT NOT NULL,
    processed_at    TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX uk_kafka_processed_offset
    ON kafka_processed_messages (consumer_group, topic, topic_partition, record_offset);
