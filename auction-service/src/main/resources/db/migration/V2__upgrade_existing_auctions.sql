ALTER TABLE auctions ADD COLUMN IF NOT EXISTS leading_bidder_id VARCHAR(255);
ALTER TABLE auctions ADD COLUMN IF NOT EXISTS winning_bidder_id VARCHAR(255);
ALTER TABLE auctions ADD COLUMN IF NOT EXISTS winning_bid_id UUID;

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
