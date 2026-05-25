ALTER TABLE auctions
    ADD COLUMN IF NOT EXISTS seller_username VARCHAR(255),
    ADD COLUMN IF NOT EXISTS ending_soon_notified BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS auction_orders (
    id              UUID PRIMARY KEY,
    auction_id      UUID NOT NULL UNIQUE REFERENCES auctions (id),
    seller_id       VARCHAR(255) NOT NULL,
    seller_username VARCHAR(255),
    buyer_id        VARCHAR(255) NOT NULL,
    buyer_username  VARCHAR(255),
    amount          NUMERIC(19, 2) NOT NULL,
    status          VARCHAR(32) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    paid_at         TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_auction_orders_seller ON auction_orders (seller_id);
CREATE INDEX IF NOT EXISTS idx_auction_orders_buyer ON auction_orders (buyer_id);
