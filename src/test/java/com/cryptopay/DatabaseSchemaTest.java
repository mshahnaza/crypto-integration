package com.cryptopay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Flyway migrations run on a real PostgreSQL, Hibernate validates the entities, and key DB guarantees hold. */
class DatabaseSchemaTest extends AbstractIntegrationTest {

    private static final String PAYMENT_INSERT = """
            INSERT INTO payments (merchant_id, idempotency_key, request_hash, client_id, amount, currency, status)
            VALUES (?, ?, repeat('a', 64), 'client-1', CAST(? AS NUMERIC), 'BTC', 'CREATED')
            """;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void migrationsCreateAllTables() {
        var tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class);

        assertThat(tables)
                .contains(
                        "merchants",
                        "clients",
                        "payments",
                        "payment_status_history",
                        "outbox_events",
                        "mock_wallets",
                        "mock_transfers");
    }

    @Test
    void sameIdempotencyKeyForSameMerchantIsRejectedByDatabase() {
        Long merchant = insertMerchant();
        insertPayment(merchant, "key-1");

        assertThatThrownBy(() -> insertPayment(merchant, "key-1"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_payments_merchant_idempotency");

        insertPayment(insertMerchant(), "key-1"); // another merchant may use the same key
    }

    @Test
    void nonPositiveAmountIsRejectedByDatabase() {
        Long merchant = insertMerchant();

        assertThatThrownBy(() -> jdbc.update(PAYMENT_INSERT, merchant, "key-0", "0"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void mockWalletCannotGoNegative() {
        jdbc.update("INSERT INTO mock_wallets (wallet_ref, currency, balance) VALUES ('neg-test', 'BTC', 1)");

        assertThatThrownBy(() -> jdbc.update("UPDATE mock_wallets SET balance = -1 WHERE wallet_ref = 'neg-test'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Long insertMerchant() {
        String unique = UUID.randomUUID().toString().replace("-", "");
        return jdbc.queryForObject(
                "INSERT INTO merchants (name, api_key_hash, wallet_ref) VALUES (?, ?, 'merchant') RETURNING id",
                Long.class,
                "shop-" + unique,
                unique + unique);
    }

    private void insertPayment(Long merchant, String key) {
        jdbc.update(PAYMENT_INSERT, merchant, key, "0.5");
    }
}
