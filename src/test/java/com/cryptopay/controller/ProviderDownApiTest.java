package com.cryptopay.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.provider.mock.MockWalletProvider;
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
    MockWalletProvider mockWallet;

    @Test
    void clientDataServiceDownGivesProviderUnavailableAndChargesNothing() throws Exception {
        BigDecimal before = mockWallet.getBalance("alice", Currency.BTC);

        mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", API_KEY)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"alice\",\"amount\":0.01,\"currency\":\"BTC\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("PROVIDER_UNAVAILABLE"))
                .andExpect(jsonPath("$.result.status").value("FAILED"))
                .andExpect(
                        jsonPath("$.result.statusMessage").value("External service unavailable, nothing was charged"))
                .andExpect(jsonPath("$.result.history[-1].reason")
                        .value("PROVIDER_UNAVAILABLE: client-data service unavailable"));

        assertThat(mockWallet.getBalance("alice", Currency.BTC)).isEqualByComparingTo(before);
    }
}
