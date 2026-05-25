ALTER TABLE auctions
    ADD COLUMN IF NOT EXISTS reserve_price NUMERIC(19, 2),
    ADD COLUMN IF NOT EXISTS reserve_met BOOLEAN;

CREATE TABLE IF NOT EXISTS watchlist (
    user_id    VARCHAR(255) NOT NULL,
    auction_id UUID NOT NULL REFERENCES auctions (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, auction_id)
);

CREATE INDEX IF NOT EXISTS idx_watchlist_user ON watchlist (user_id);
