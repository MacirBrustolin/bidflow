-- Com o nome de quem deu o lance, o leilão sabe quem venceu sem perguntar ao bid-service. Os lances anteriores ficam sem nome.
ALTER TABLE accepted_bids ADD COLUMN bidder_username VARCHAR(255);

CREATE INDEX idx_accepted_bids_auction_amount ON accepted_bids (auction_id, amount DESC);
