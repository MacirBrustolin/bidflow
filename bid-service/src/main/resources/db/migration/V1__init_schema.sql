CREATE TABLE IF NOT EXISTS bids (
    id         UUID PRIMARY KEY,
    auction_id UUID NOT NULL,
    bidder_id  VARCHAR(255) NOT NULL,
    amount     NUMERIC(19, 2) NOT NULL,
    placed_at  TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_bids_auction_placed_at ON bids (auction_id, placed_at DESC);
CREATE INDEX IF NOT EXISTS idx_bids_auction_amount ON bids (auction_id, amount DESC, placed_at DESC);

CREATE TABLE IF NOT EXISTS bid_idempotency (
    id               UUID PRIMARY KEY,
    bidder_id        VARCHAR(255) NOT NULL,
    idempotency_key  VARCHAR(128) NOT NULL,
    bid_id           UUID NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_bid_idempotency UNIQUE (bidder_id, idempotency_key)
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
