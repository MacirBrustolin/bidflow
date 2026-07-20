CREATE TABLE outbox_messages (
    id           UUID PRIMARY KEY,
    topic        VARCHAR(255) NOT NULL,
    message_key  VARCHAR(255) NOT NULL,
    payload_type VARCHAR(255) NOT NULL,
    payload      TEXT NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_payment_outbox_unpublished
    ON outbox_messages (created_at)
    WHERE published_at IS NULL;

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
