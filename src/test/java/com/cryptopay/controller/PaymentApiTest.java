package com.cryptopay.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.db.entity.Client;
import com.cryptopay.db.entity.Merchant;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.db.repository.ClientRepository;
import com.cryptopay.dto.payment.request.ChargeRequest;
import com.cryptopay.provider.mock.MockWalletProvider;
import com.cryptopay.security.AuthenticatedMerchant;
import com.cryptopay.service.PaymentService;
import com.cryptopay.util.Hashing;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** End-to-end through HTTP, real PostgreSQL, mock wallet (demo data from DemoDataSeeder). */
@AutoConfigureMockMvc
class PaymentApiTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    MockWalletProvider mockWallet;

    @Autowired
    ClientRepository clientRepository;

    @Autowired
    PaymentService paymentService;

    @Test
    void chargesClientSuccessfully() throws Exception {
        String client = clientWithWallet("1.0");
        BigDecimal merchantBefore = balance("merchant");

        charge(UUID.randomUUID().toString(), client, "0.25")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Charged successfully"))
                .andExpect(jsonPath("$.result.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.result.amount").value("0.25000000"))
                .andExpect(jsonPath("$.result.txId").isNotEmpty())
                .andExpect(jsonPath("$.result.history[*].toStatus")
                        .value(contains(
                                "CREATED",
                                "CLIENT_CHECKING",
                                "CLIENT_DATA_REQUESTED",
                                "BALANCE_CHECKING",
                                "WITHDRAWING",
                                "CONFIRMING",
                                "SUCCEEDED")));

        assertThat(balance(client)).isEqualByComparingTo("0.75");
        assertThat(balance("merchant")).isEqualByComparingTo(merchantBefore.add(new BigDecimal("0.25")));
    }

    @Test
    void repeatedRequestReturnsSamePaymentAndChargesOnlyOnce() throws Exception {
        String client = clientWithWallet("1.0");
        String key = UUID.randomUUID().toString();

        String first = body(charge(key, client, "0.1").andExpect(status().isCreated()));
        String second = body(charge(key, client, "0.1")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true")));

        assertThat(json.readTree(second).at("/result/id"))
                .isEqualTo(json.readTree(first).at("/result/id"));
        assertThat(balance(client)).isEqualByComparingTo("0.9");
    }

    @Test
    void sameKeyWithDifferentBodyIsRejected() throws Exception {
        String client = clientWithWallet("1.0");
        String key = UUID.randomUUID().toString();
        charge(key, client, "0.1").andExpect(status().isCreated());

        charge(key, client, "0.2")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("DUPLICATE_REQUEST"));
        assertThat(balance(client)).isEqualByComparingTo("0.9");
    }

    @Test
    void businessFailuresHaveClearCodes() throws Exception {
        charge(UUID.randomUUID().toString(), "nobody", "0.1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("CLIENT_NOT_FOUND"))
                .andExpect(jsonPath("$.result.status").value("CLIENT_NOT_FOUND"));
        charge(UUID.randomUUID().toString(), "carol", "0.1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.result.status").value("WALLET_NOT_FOUND"));
        charge(UUID.randomUUID().toString(), "dave", "0.1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.result.status").value("FAILED"))
                .andExpect(jsonPath("$.result.failureCode").value("CLIENT_REJECTED"));
        charge(UUID.randomUUID().toString(), "bob", "0.5")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.result.statusMessage").value("Not enough funds in the client's wallet"));
    }

    @Test
    void invalidRequestsAreRejectedBeforeAnyCharge() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("alice", "0.1", "BTC")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("IDEMPOTENCY_KEY_REQUIRED"));
        charge(UUID.randomUUID().toString(), "alice", "-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.result.detail").value("amount: amount must be greater than zero"));
        perform(UUID.randomUUID().toString(), body("alice", "0.1", "DOGE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.detail").value("Unsupported currency: DOGE"));
        charge(UUID.randomUUID().toString(), "alice", "0.000000001").andExpect(status().isBadRequest());
        perform(UUID.randomUUID().toString(), "{not json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.detail").value("Malformed JSON body"));
    }

    @Test
    void requestsWithoutValidApiKeyAreUnauthorized() throws Exception {
        mvc.perform(get("/api/v1/payments/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/payments/1").header("X-API-Key", "wrong")).andExpect(status().isUnauthorized());
    }

    @Test
    void paymentCanBeReadWithHistoryOnlyByItsMerchant() throws Exception {
        String client = clientWithWallet("1.0");
        long id = json.readTree(body(charge(UUID.randomUUID().toString(), client, "0.1")))
                .at("/result/id")
                .asLong();

        mvc.perform(get("/api/v1/payments/" + id).header("X-API-Key", API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.result.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.result.history.length()").value(7));

        String otherKey = "other-" + UUID.randomUUID();
        merchantRepository.save(Merchant.builder()
                .name("Other " + otherKey)
                .apiKeyHash(Hashing.sha256Hex(otherKey))
                .walletRef("merchant")
                .build());
        mvc.perform(get("/api/v1/payments/" + id).header("X-API-Key", otherKey))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("PAYMENT_NOT_FOUND"));
        mvc.perform(get("/api/v1/payments/abc").header("X-API-Key", API_KEY)).andExpect(status().isBadRequest());
    }

    @Test
    void filterReturnsPaymentsOfTheClientNewestFirst() throws Exception {
        String client = clientWithWallet("1.0");
        long first = json.readTree(body(charge(UUID.randomUUID().toString(), client, "0.1")))
                .at("/result/id")
                .asLong();
        long second = json.readTree(body(charge(UUID.randomUUID().toString(), client, "5")))
                .at("/result/id")
                .asLong();

        mvc.perform(post("/api/v1/payments/filter")
                        .header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + client + "\",\"page\":1,\"size\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.page").value(1))
                .andExpect(jsonPath("$.result.content[0].id").value(second))
                .andExpect(jsonPath("$.result.content[1].id").value(first))
                .andExpect(jsonPath("$.result.content[0].history").doesNotExist());

        mvc.perform(post("/api/v1/payments/filter")
                        .header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + client + "\",\"statuses\":[\"INSUFFICIENT_FUNDS\"]}"))
                .andExpect(jsonPath("$.result.totalElements").value(1))
                .andExpect(jsonPath("$.result.content[0].id").value(second));
    }

    @Test
    void parallelChargesNeverSpendMoreThanTheBalance() throws Exception {
        String client = clientWithWallet("1.0");
        List<Callable<PaymentStatus>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String key = UUID.randomUUID().toString();
            tasks.add(() -> paymentService
                    .charge(merchant(), key, request(client, "0.3"))
                    .payment()
                    .getStatus());
        }

        List<PaymentStatus> results = runInParallel(tasks);

        assertThat(results).filteredOn(s -> s == PaymentStatus.SUCCEEDED).hasSize(3);
        assertThat(balance(client)).isEqualByComparingTo("0.1");
    }

    @Test
    void parallelRequestsWithSameKeyCreateOnePayment() throws Exception {
        String client = clientWithWallet("1.0");
        String key = UUID.randomUUID().toString();
        List<Callable<Long>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> paymentService
                    .charge(merchant(), key, request(client, "0.1"))
                    .payment()
                    .getId());
        }

        List<Long> paymentIds = runInParallel(tasks);

        assertThat(paymentIds).containsOnly(paymentIds.getFirst());
        assertThat(balance(client)).isEqualByComparingTo("0.9");
    }

    // --- helpers ---

    private ResultActions charge(String idempotencyKey, String clientId, String amount) throws Exception {
        return perform(idempotencyKey, body(clientId, amount, "BTC"));
    }

    private ResultActions perform(String idempotencyKey, String body) throws Exception {
        return mvc.perform(post("/api/v1/payments")
                .header("X-API-Key", API_KEY)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String body(String clientId, String amount, String currency) throws Exception {
        JsonNode node = json.createObjectNode()
                .put("clientId", clientId)
                .put("amount", new BigDecimal(amount))
                .put("currency", currency)
                .put("reference", "test");
        return json.writeValueAsString(node);
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static ChargeRequest request(String clientId, String amount) {
        return ChargeRequest.builder()
                .clientId(clientId)
                .amount(new BigDecimal(amount))
                .currency("BTC")
                .build();
    }

    private AuthenticatedMerchant merchant() {
        return new AuthenticatedMerchant(demoMerchantId(), "Demo Shop", "merchant");
    }

    /** A fresh client with its own wallet, so tests do not affect each other. */
    private String clientWithWallet(String balance) {
        String clientId = "client-" + UUID.randomUUID();
        mockWallet.createWalletIfMissing(clientId, new BigDecimal(balance));
        clientRepository.save(Client.builder()
                .merchant(merchantRepository.getReferenceById(demoMerchantId()))
                .externalId(clientId)
                .walletRef(clientId)
                .build());
        return clientId;
    }

    private BigDecimal balance(String walletRef) {
        return mockWallet.getBalance(walletRef, Currency.BTC);
    }

    private static <T> List<T> runInParallel(List<Callable<T>> tasks) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(tasks)) {
                results.add(future.get());
            }
            return results;
        }
    }
}
