package com.cryptopay.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.wallet.adapter.mock.MockWalletGateway;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** The external client-data service is down: the API answers clearly and no money moves. */
@AutoConfigureMockMvc
@TestPropertySource(
        properties = {
            "client-data.provider=http",
            "client-data.base-url=http://127.0.0.1:1",
            "client-data.timeout=300ms",
            "resilience.retry-wait=10ms"
        })
class ProviderDownApiTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    MockWalletGateway mockWallet;

    @Test
    void clientDataServiceDownGivesProviderUnavailableAndChargesNothing() throws Exception {
        BigDecimal before = mockWallet.getBalance("alice", CurrencyRegistry.BTC).amount();

        mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", "test-key")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"alice\",\"amount\":0.01,\"currency\":\"BTC\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureCode").value("PROVIDER_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("External service unavailable, nothing was charged"))
                .andExpect(jsonPath("$.history[-1].reason")
                        .value("PROVIDER_UNAVAILABLE: client-data service unavailable"));

        assertThat(mockWallet.getBalance("alice", CurrencyRegistry.BTC).amount())
                .isEqualByComparingTo(before);
    }
}
