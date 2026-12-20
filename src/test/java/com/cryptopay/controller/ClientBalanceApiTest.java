package com.cryptopay.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.db.entity.Merchant;
import com.cryptopay.exception.ProviderUnavailableException;
import com.cryptopay.provider.mock.MockWalletProvider;
import com.cryptopay.util.Hashing;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@AutoConfigureMockMvc
class ClientBalanceApiTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoSpyBean
    MockWalletProvider wallet;

    @Test
    void returnsExactBalance() throws Exception {
        balance("bob", API_KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.clientId").value("bob"))
                .andExpect(jsonPath("$.result.balance").value("0.00010000"))
                .andExpect(jsonPath("$.result.currency").value("BTC"));
    }

    @Test
    void unknownClientAndMissingWalletAreDifferentErrors() throws Exception {
        balance("nobody", API_KEY)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("CLIENT_NOT_FOUND"));
        balance("carol", API_KEY)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("WALLET_NOT_FOUND"));
    }

    @Test
    void unsupportedCurrencyIsRejected() throws Exception {
        mvc.perform(get("/api/v1/clients/bob/balance?currency=DOGE").header("X-API-Key", API_KEY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("VALIDATION_ERROR"));
    }

    @Test
    void balanceIsVisibleOnlyToTheClientsMerchant() throws Exception {
        mvc.perform(get("/api/v1/clients/bob/balance")).andExpect(status().isUnauthorized());

        String otherKey = "other-" + UUID.randomUUID();
        merchantRepository.save(Merchant.builder()
                .name("Other " + otherKey)
                .apiKeyHash(Hashing.sha256Hex(otherKey))
                .walletRef("merchant")
                .build());
        balance("bob", otherKey)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("CLIENT_NOT_FOUND"));
    }

    @Test
    void walletNodeDownGivesServiceUnavailable() throws Exception {
        doThrow(new ProviderUnavailableException("connection refused to 10.0.0.5"))
                .when(wallet)
                .getBalance(eq("dave"), any());

        balance("dave", API_KEY)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("PROVIDER_UNAVAILABLE"))
                .andExpect(jsonPath("$.result.detail").value("External service unavailable, try again later"));
    }

    private ResultActions balance(String clientId, String apiKey) throws Exception {
        return mvc.perform(get("/api/v1/clients/" + clientId + "/balance").header("X-API-Key", apiKey));
    }
}
