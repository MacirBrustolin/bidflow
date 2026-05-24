CREATE TABLE IF NOT EXISTS auctions (
    id              UUID PRIMARY KEY,
    title           VARCHAR(255) NOT NULL,
    description     VARCHAR(2000),
    seller_id       VARCHAR(255) NOT NULL,
    status          VARCHAR(32) NOT NULL,
    starting_price  NUMERIC(19, 2) NOT NULL,
    current_price   NUMERIC(19, 2) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    started_at      TIMESTAMPTZ,
    ended_at        TIMESTAMPTZ,
    leading_bidder_id VARCHAR(255),
    winning_bidder_id VARCHAR(255),
    winning_bid_id  UUID
);

CREATE TABLE IF NOT EXISTS outbox_messages (
    id           UUID PRIMARY KEY,
    topic        VARCHAR(255) NOT NULL,
    message_key  VARCHAR(255) NOT NULL,
    payload_type VARCHAR(255) NOT NULL,
    payload      TEXT NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_outbox_unpublished
    ON outbox_messages (created_at)
    WHERE published_at IS NULL;
