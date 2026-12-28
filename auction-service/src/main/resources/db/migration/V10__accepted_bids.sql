-- Lances que cada leilão já aceitou. Com isso, repetir um pedido de aceite devolve a mesma resposta.
CREATE TABLE accepted_bids (
    bid_id             UUID PRIMARY KEY,
    auction_id         UUID NOT NULL REFERENCES auctions (id),
    bidder_id          VARCHAR(255) NOT NULL,
    amount             NUMERIC(19, 2) NOT NULL,
    previous_leader_id VARCHAR(255),
    accepted_at        TIMESTAMPTZ NOT NULL
);
