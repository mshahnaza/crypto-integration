-- ============================================================================
-- V2: Tables of the mock wallet (wallet.provider=mock): a fake wallet network in our DB
-- ============================================================================

-- ============================================================================
-- PART 1: TABLES
-- ============================================================================

CREATE TABLE IF NOT EXISTS mock_wallets (
    id          BIGSERIAL      PRIMARY KEY,
    wallet_ref  VARCHAR(255)   NOT NULL,
    currency    VARCHAR(10)    NOT NULL,
    balance     DECIMAL(38,18) NOT NULL CHECK (balance >= 0),
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ,
    deleted     BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_mock_wallets_ref UNIQUE (wallet_ref)
);

CREATE TABLE IF NOT EXISTS mock_transfers (
    id           BIGSERIAL      PRIMARY KEY,
    tx_id        VARCHAR(128)   NOT NULL UNIQUE,
    from_wallet  VARCHAR(255)   NOT NULL,
    to_wallet    VARCHAR(255)   NOT NULL,
    amount       DECIMAL(38,18) NOT NULL,
    currency     VARCHAR(10)    NOT NULL,
    reference    VARCHAR(255)   NOT NULL,
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ,
    deleted      BOOLEAN        NOT NULL DEFAULT FALSE
);

-- ============================================================================
-- PART 2: INDEXES
-- ============================================================================

CREATE INDEX IF NOT EXISTS ix_mock_transfers_reference ON mock_transfers (from_wallet, reference);

-- ============================================================================
-- PART 3: COMMENTS
-- ============================================================================

COMMENT ON TABLE mock_wallets IS 'Mock wallet balances; CHECK (balance >= 0) forbids overdraft';
COMMENT ON TABLE mock_transfers IS 'Mock wallet transfers, confirmed immediately';
