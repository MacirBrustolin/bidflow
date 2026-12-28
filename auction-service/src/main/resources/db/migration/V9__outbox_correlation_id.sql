-- TEXT porque o valor pode vir do cliente, no cabeçalho X-Correlation-Id. Nulo só nas linhas antigas.
ALTER TABLE outbox_messages ADD COLUMN correlation_id TEXT;
