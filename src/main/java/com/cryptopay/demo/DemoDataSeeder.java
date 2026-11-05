package com.cryptopay.demo;

import com.cryptopay.shared.Hashing;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Creates a demo merchant and clients so the service can be shown right after start:
 * <ul>
 *   <li>alice - has a wallet with money (success)</li>
 *   <li>bob   - has a wallet with almost no money (INSUFFICIENT_FUNDS)</li>
 *   <li>carol - has no wallet (WALLET_NOT_FOUND)</li>
 *   <li>dave  - has a wallet but is BLOCKED in the client-data service (CLIENT_REJECTED)</li>
 * </ul>
 * Wallet names are the same in the mock wallet and in the Bitcoin regtest node.
 */
@Component
@ConditionalOnProperty(name = "demo.enabled", havingValue = "true")
class DemoDataSeeder implements ApplicationRunner {

    static final UUID DEMO_MERCHANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final JdbcClient jdbc;
    private final String apiKey;

    DemoDataSeeder(JdbcClient jdbc, @Value("${demo.api-key}") String apiKey) {
        this.jdbc = jdbc;
        this.apiKey = apiKey;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.sql("""
                        INSERT INTO merchants (id, name, api_key_hash, wallet_ref) VALUES (?, 'Demo Shop', ?, 'merchant')
                        ON CONFLICT (id) DO UPDATE SET api_key_hash = EXCLUDED.api_key_hash""")
                .params(DEMO_MERCHANT_ID, Hashing.sha256Hex(apiKey))
                .update();
        client("alice", "alice");
        client("bob", "bob");
        client("carol", null);
        client("dave", "dave");
        log.info("Demo merchant 'Demo Shop' and clients alice, bob, carol, dave are ready");
    }

    private void client(String clientId, String walletRef) {
        jdbc.sql("""
                        INSERT INTO clients (id, merchant_id, external_id, wallet_ref) VALUES (?, ?, ?, ?)
                        ON CONFLICT (merchant_id, external_id) DO NOTHING""")
                .params(UUID.randomUUID(), DEMO_MERCHANT_ID, clientId, walletRef)
                .update();
    }
}
