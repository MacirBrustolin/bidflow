CREATE TABLE IF NOT EXISTS user_notifications (
    id          UUID PRIMARY KEY,
    user_id     VARCHAR(255) NOT NULL,
    type        VARCHAR(64) NOT NULL,
    title       VARCHAR(255) NOT NULL,
    body        VARCHAR(2000) NOT NULL,
    auction_id  UUID,
    order_id    UUID,
    read_flag   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_notifications_user_created
    ON user_notifications (user_id, created_at DESC);
