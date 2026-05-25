ALTER TABLE bids
    ADD COLUMN IF NOT EXISTS bidder_username VARCHAR(255),
    ADD COLUMN IF NOT EXISTS auto_generated BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS proxy_bids (
    auction_id  UUID NOT NULL,
    bidder_id   VARCHAR(255) NOT NULL,
    max_amount  NUMERIC(19, 2) NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (auction_id, bidder_id)
);
