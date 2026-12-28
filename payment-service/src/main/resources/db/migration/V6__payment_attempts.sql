-- Número da tentativa de cobrança e o momento em que ela começou (veja Payment.beginProcessing)
ALTER TABLE payments
    ADD COLUMN attempt INT NOT NULL DEFAULT 0,
    ADD COLUMN processing_started_at TIMESTAMPTZ;
