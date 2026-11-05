-- Callbacks (FR-12) through a transactional outbox: the event row is written in the same transaction
-- as the final payment status, so a completed payment can never "forget" to notify the merchant.

ALTER TABLE payments ADD COLUMN callback_url VARCHAR(2048);

CREATE TABLE outbox_events (
    id               UUID          PRIMARY KEY,
    payment_id       UUID          NOT NULL REFERENCES payments (id),
    merchant_id      UUID          NOT NULL,
    event_type       VARCHAR(64)   NOT NULL,
    payment_status   VARCHAR(32)   NOT NULL,
    failure_code     VARCHAR(64),
    callback_url     VARCHAR(2048),
    occurred_at      TIMESTAMPTZ   NOT NULL,
    delivery_status  VARCHAR(16)   NOT NULL DEFAULT 'PENDING',   -- PENDING | SENT | GIVEN_UP
    attempts         INTEGER       NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ   NOT NULL,
    sent_at          TIMESTAMPTZ,
    last_error       TEXT
);

CREATE INDEX ix_outbox_due ON outbox_events (next_attempt_at) WHERE delivery_status = 'PENDING';

-- For "latest payments of a merchant" (GET /api/v1/payments).
CREATE INDEX ix_payments_merchant_created ON payments (merchant_id, created_at DESC);
