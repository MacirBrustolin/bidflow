-- created_at não garante a ordem: dois eventos podem ter o mesmo instante, e o relógio varia entre réplicas.
-- position é um número crescente dado pelo banco na ordem em que as linhas são inseridas.
ALTER TABLE outbox_messages ADD COLUMN position BIGINT GENERATED ALWAYS AS IDENTITY;

DROP INDEX IF EXISTS idx_payment_outbox_unpublished;

CREATE INDEX idx_payment_outbox_unpublished
    ON outbox_messages (position)
    WHERE published_at IS NULL;
