-- ============================================================================
-- V1: Merchants, clients, payments, status history, outbox
-- ============================================================================
-- Every table has: id, created_at, updated_at, deleted (soft delete), see BaseEntity.
-- Forward-only: never edit an applied migration, add a new V<n>__*.sql instead.

-- ============================================================================
-- PART 1: TABLES
-- ============================================================================

-- Merchant services that call our API. API keys are stored only as SHA-256 hashes.
CREATE TABLE IF NOT EXISTS merchants (
    id            BIGSERIAL    PRIMARY KEY,
    name          VARCHAR(255) NOT NULL UNIQUE,
    api_key_hash  VARCHAR(64)     NOT NULL UNIQUE,
    wallet_ref    VARCHAR(255) NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ,
    deleted       BOOLEAN      NOT NULL DEFAULT FALSE
);

-- Clients of a merchant and the custodial wallet of each client.
CREATE TABLE IF NOT EXISTS clients (
    id            BIGSERIAL    PRIMARY KEY,
    merchant_id   BIGINT       NOT NULL REFERENCES merchants (id),
    external_id   VARCHAR(128) NOT NULL,
    wallet_ref    VARCHAR(255),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ,
    deleted       BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_clients_merchant_external UNIQUE (merchant_id, external_id)
);

-- One row per charge request.
CREATE TABLE IF NOT EXISTS payments (
    id               BIGSERIAL      PRIMARY KEY,
    merchant_id      BIGINT         NOT NULL REFERENCES merchants (id),
    idempotency_key  VARCHAR(255)   NOT NULL,
    request_hash     VARCHAR(64)       NOT NULL,
    client_id        VARCHAR(128)   NOT NULL,
    amount           DECIMAL(38,18) NOT NULL CHECK (amount > 0),
    currency         VARCHAR(10)    NOT NULL,
    reference        VARCHAR(255),
    callback_url     VARCHAR(2048),
    status           VARCHAR(32)    NOT NULL,
    failure_code     VARCHAR(64),
    tx_id            VARCHAR(128),
    version          BIGINT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ,
    deleted          BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_payments_merchant_idempotency UNIQUE (merchant_id, idempotency_key)
);

-- Audit trail: one row per status change, append-only. created_at = moment of the change.
CREATE TABLE IF NOT EXISTS payment_status_history (
    id           BIGSERIAL    PRIMARY KEY,
    payment_id   BIGINT       NOT NULL REFERENCES payments (id),
    from_status  VARCHAR(32),
    to_status    VARCHAR(32)  NOT NULL,
    reason       TEXT         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE
);

-- Transactional outbox: "payment finished" events, written in the same transaction as the final status.
CREATE TABLE IF NOT EXISTS outbox_events (
    id               BIGSERIAL     PRIMARY KEY,
    payment_id       BIGINT        NOT NULL REFERENCES payments (id),
    merchant_id      BIGINT        NOT NULL REFERENCES merchants (id),
    event_type       VARCHAR(64)   NOT NULL,
    payment_status   VARCHAR(32)   NOT NULL,
    failure_code     VARCHAR(64),
    callback_url     VARCHAR(2048),
    occurred_at      TIMESTAMPTZ   NOT NULL,
    delivery_status  VARCHAR(16)   NOT NULL DEFAULT 'PENDING'
        CHECK (delivery_status IN ('PENDING', 'SENT', 'GIVEN_UP')),
    attempts         INTEGER       NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ   NOT NULL,
    sent_at          TIMESTAMPTZ,
    last_error       TEXT,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ,
    deleted          BOOLEAN       NOT NULL DEFAULT FALSE
);

-- ============================================================================
-- PART 2: INDEXES
-- ============================================================================

CREATE INDEX IF NOT EXISTS ix_payments_status_updated ON payments (status, updated_at);
CREATE INDEX IF NOT EXISTS ix_payments_merchant_created ON payments (merchant_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_status_history_payment ON payment_status_history (payment_id, id);
CREATE INDEX IF NOT EXISTS ix_outbox_due ON outbox_events (next_attempt_at) WHERE delivery_status = 'PENDING';

-- ============================================================================
-- PART 3: COMMENTS
-- ============================================================================

COMMENT ON TABLE merchants IS 'Services that call the API (X-API-Key)';
COMMENT ON TABLE clients IS 'Clients of a merchant and their custodial crypto wallet';
COMMENT ON TABLE payments IS 'Charge requests; status follows PaymentStateMachine';
COMMENT ON COLUMN payments.version IS 'Optimistic locking: an outdated copy cannot overwrite newer data';
COMMENT ON CONSTRAINT uq_payments_merchant_idempotency ON payments IS 'Idempotency: one payment per key';
COMMENT ON TABLE payment_status_history IS 'Every status change of a payment, append-only';
COMMENT ON TABLE outbox_events IS 'Callbacks to merchants, delivered at least once';
