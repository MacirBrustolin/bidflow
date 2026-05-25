CREATE TABLE payments (
    id                 UUID PRIMARY KEY,
    order_id           UUID NOT NULL UNIQUE,
    auction_id         UUID NOT NULL,
    buyer_id           VARCHAR(255) NOT NULL,
    seller_id          VARCHAR(255) NOT NULL,
    amount             NUMERIC(19, 2) NOT NULL,
    status             VARCHAR(32) NOT NULL,
    gateway_reference  VARCHAR(255),
    created_at         TIMESTAMPTZ NOT NULL,
    completed_at       TIMESTAMPTZ
);

CREATE INDEX idx_payments_buyer_created ON payments (buyer_id, created_at DESC);
