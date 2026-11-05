-- Tables used only by MockWalletGateway (wallet.provider=mock): a fake wallet network in our DB.

CREATE TABLE mock_wallets (
    wallet_ref  VARCHAR(255)   PRIMARY KEY,
    currency    VARCHAR(10)    NOT NULL,
    balance     NUMERIC(38,18) NOT NULL CHECK (balance >= 0)   -- the DB itself forbids overdraft
);

CREATE TABLE mock_transfers (
    tx_id        VARCHAR(128)   PRIMARY KEY,
    from_wallet  VARCHAR(255)   NOT NULL,
    to_wallet    VARCHAR(255)   NOT NULL,
    amount       NUMERIC(38,18) NOT NULL,
    currency     VARCHAR(10)    NOT NULL,
    reference    VARCHAR(255)   NOT NULL,
    created_at   TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ix_mock_transfers_reference ON mock_transfers (from_wallet, reference);
