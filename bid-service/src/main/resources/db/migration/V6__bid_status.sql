-- Os lances existentes foram gravados depois do aceite do leilão, e por isso já nascem ACCEPTED.
-- O valor padrão também atende a versão anterior do serviço, que ainda roda durante a atualização.
ALTER TABLE bids ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACCEPTED';
ALTER TABLE bids ADD COLUMN rejection_reason TEXT;
ALTER TABLE bids ADD COLUMN max_amount NUMERIC(19, 2);

-- Quase todos os lances estão terminados. Este índice guarda só os que faltam.
CREATE INDEX idx_bids_pending ON bids (placed_at) WHERE status = 'PENDING';
