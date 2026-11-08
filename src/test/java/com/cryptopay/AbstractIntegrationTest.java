package com.cryptopay;

import com.cryptopay.config.DemoDataSeeder;
import com.cryptopay.db.repository.MerchantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;

/** One real PostgreSQL (Docker) shared by all integration tests; mock wallet and mock client-data service. */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String API_KEY = "test-key";

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected MerchantRepository merchantRepository;

    protected Long demoMerchantId() {
        return merchantRepository
                .findByNameAndDeletedFalse(DemoDataSeeder.DEMO_MERCHANT)
                .orElseThrow()
                .getId();
    }
}
