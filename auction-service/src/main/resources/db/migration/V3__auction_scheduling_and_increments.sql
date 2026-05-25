ALTER TABLE auctions
    ADD COLUMN IF NOT EXISTS ends_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS min_bid_increment NUMERIC(19, 2) NOT NULL DEFAULT 1.00;

CREATE INDEX IF NOT EXISTS idx_auctions_live_ends_at
    ON auctions (ends_at)
    WHERE status = 'LIVE' AND ends_at IS NOT NULL;
