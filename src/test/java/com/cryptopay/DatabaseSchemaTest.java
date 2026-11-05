package com.cryptopay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Flyway migrations run on a real PostgreSQL and the key DB guarantees hold. */
class DatabaseSchemaTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void migrationsCreateAllTables() {
        var tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class);

        assertThat(tables)
                .contains(
                        "merchants", "clients", "payments", "payment_status_history", "mock_wallets", "mock_transfers");
    }

    @Test
    void sameIdempotencyKeyForSameMerchantIsRejectedByDatabase() {
        UUID merchant = insertMerchant();
        insertPayment(merchant, "key-1");

        assertThatThrownBy(() -> insertPayment(merchant, "key-1"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_payments_merchant_idempotency");

        // Another merchant may use the same key.
        insertPayment(insertMerchant(), "key-1");
    }

    @Test
    void nonPositiveAmountIsRejectedByDatabase() {
        UUID merchant = insertMerchant();

        assertThatThrownBy(() -> jdbc.update(PAYMENT_INSERT, UUID.randomUUID(), merchant, "key-0", "0"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static final String PAYMENT_INSERT = """
            INSERT INTO payments (id, merchant_id, idempotency_key, request_hash, client_id, amount, currency,
                                  status, created_at, updated_at)
            VALUES (?, ?, ?, repeat('a', 64), 'client-1', CAST(? AS NUMERIC), 'BTC', 'CREATED', now(), now())
            """;

    private UUID insertMerchant() {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO merchants (id, name, api_key_hash, wallet_ref) VALUES (?, 'shop', ?, 'merchant')",
                id,
                id.toString().replace("-", "") + "0".repeat(32));
        return id;
    }

    private void insertPayment(UUID merchant, String key) {
        jdbc.update(PAYMENT_INSERT, UUID.randomUUID(), merchant, key, "0.5");
    }
}
