-- Initial schema. Every later change goes into a new V<n>__*.sql file; never edit an applied one.

-- Merchant services that call our API. API keys are stored only as SHA-256 hashes.
CREATE TABLE merchants (
    id            UUID         PRIMARY KEY,
    name          VARCHAR(255) NOT NULL,
    api_key_hash  CHAR(64)     NOT NULL UNIQUE,
    wallet_ref    VARCHAR(255) NOT NULL,                    -- merchant (receiving) wallet
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Client registry: which clients a merchant has and which custodial wallet belongs to each.
CREATE TABLE clients (
    id           UUID         PRIMARY KEY,
    merchant_id  UUID         NOT NULL REFERENCES merchants (id),
    external_id  VARCHAR(128) NOT NULL,                     -- clientId used in the API
    wallet_ref   VARCHAR(255),                              -- NULL = client has no wallet
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_clients_merchant_external UNIQUE (merchant_id, external_id)
);

CREATE TABLE payments (
    id               UUID           PRIMARY KEY,
    merchant_id      UUID           NOT NULL REFERENCES merchants (id),
    idempotency_key  VARCHAR(255)   NOT NULL,
    request_hash     CHAR(64)       NOT NULL,
    client_id        VARCHAR(128)   NOT NULL,
    amount           NUMERIC(38,18) NOT NULL CHECK (amount > 0),
    currency         VARCHAR(10)    NOT NULL,
    reference        VARCHAR(255),
    status           VARCHAR(32)    NOT NULL,
    failure_code     VARCHAR(64),
    tx_id            VARCHAR(128),
    created_at       TIMESTAMPTZ    NOT NULL,
    updated_at       TIMESTAMPTZ    NOT NULL,
    version          BIGINT         NOT NULL DEFAULT 0,     -- optimistic locking
    -- The real idempotency guarantee: works across any number of app instances.
    CONSTRAINT uq_payments_merchant_idempotency UNIQUE (merchant_id, idempotency_key)
);

-- Used by the confirmation job.
CREATE INDEX ix_payments_status_updated ON payments (status, updated_at);

-- Audit trail: one row per status change, append-only.
CREATE TABLE payment_status_history (
    id           BIGSERIAL    PRIMARY KEY,
    payment_id   UUID         NOT NULL REFERENCES payments (id),
    from_status  VARCHAR(32),                               -- NULL for the initial CREATED row
    to_status    VARCHAR(32)  NOT NULL,
    reason       TEXT         NOT NULL,
    changed_at   TIMESTAMPTZ  NOT NULL
);

CREATE INDEX ix_status_history_payment ON payment_status_history (payment_id, id);
