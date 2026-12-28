-- Antes, uma mensagem era reconhecida pela posição no tópico, que muda quando o evento é enviado de novo.
-- Agora é reconhecida pelo id do evento. As linhas antigas ganham um id formado pela posição.
ALTER TABLE kafka_processed_messages ADD COLUMN event_id VARCHAR(255);

UPDATE kafka_processed_messages
SET event_id = topic || '-' || topic_partition || '-' || record_offset;

ALTER TABLE kafka_processed_messages ALTER COLUMN event_id SET NOT NULL;

DROP INDEX uk_kafka_processed_offset;

CREATE UNIQUE INDEX uk_kafka_processed_event
    ON kafka_processed_messages (consumer_group, event_id);
