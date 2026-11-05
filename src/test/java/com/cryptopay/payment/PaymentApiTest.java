package com.cryptopay.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.merchant.domain.Merchant;
import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.application.ChargeClientUseCase;
import com.cryptopay.payment.application.ChargeClientUseCase.ChargeCommand;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.shared.Hashing;
import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.wallet.adapter.mock.MockWalletGateway;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** End-to-end through HTTP, real PostgreSQL, mock wallet and mock ABC (demo data from DemoDataSeeder). */
@AutoConfigureMockMvc
class PaymentApiTest extends AbstractIntegrationTest {

    private static final String API_KEY = "test-key";
    private static final UUID DEMO_MERCHANT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MockWalletGateway mockWallet;

    @Autowired
    ChargeClientUseCase chargeClient;

    @Test
    void chargesClientSuccessfully() throws Exception {
        String client = clientWithWallet("1.0");
        BigDecimal merchantBefore = balance("merchant");

        charge(UUID.randomUUID().toString(), client, "0.25")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.message").value("Charged successfully"))
                .andExpect(jsonPath("$.amount").value("0.25000000"))
                .andExpect(jsonPath("$.txId").isNotEmpty())
                .andExpect(jsonPath("$.history[*].to")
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

        String first = charge(key, client, "0.1")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String second = charge(key, client, "0.1")
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(json.readTree(second).get("paymentId"))
                .isEqualTo(json.readTree(first).get("paymentId"));
        assertThat(balance(client)).isEqualByComparingTo("0.9");
    }

    @Test
    void sameKeyWithDifferentBodyIsRejected() throws Exception {
        String client = clientWithWallet("1.0");
        String key = UUID.randomUUID().toString();
        charge(key, client, "0.1").andExpect(status().isCreated());

        charge(key, client, "0.2")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REQUEST"));
        assertThat(balance(client)).isEqualByComparingTo("0.9");
    }

    @Test
    void businessFailuresHaveClearCodes() throws Exception {
        charge(UUID.randomUUID().toString(), "nobody", "0.1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("CLIENT_NOT_FOUND"));
        charge(UUID.randomUUID().toString(), "carol", "0.1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("WALLET_NOT_FOUND"));
        charge(UUID.randomUUID().toString(), "dave", "0.1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureCode").value("CLIENT_REJECTED"));
        charge(UUID.randomUUID().toString(), "bob", "0.5")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.message").value("Not enough funds in the client's wallet"));
    }

    @Test
    void invalidRequestsAreRejectedBeforeAnyCharge() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("alice", "0.1", "BTC")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
        charge(UUID.randomUUID().toString(), "alice", "-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        perform(UUID.randomUUID().toString(), body("alice", "0.1", "DOGE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported currency: DOGE"));
        charge(UUID.randomUUID().toString(), "alice", "0.000000001").andExpect(status().isBadRequest());
    }

    @Test
    void requestsWithoutValidApiKeyAreUnauthorized() throws Exception {
        mvc.perform(get("/api/v1/payments/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/payments/" + UUID.randomUUID()).header("X-API-Key", "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void paymentCanBeReadWithHistoryOnlyByItsMerchant() throws Exception {
        String client = clientWithWallet("1.0");
        String id = json.readTree(charge(UUID.randomUUID().toString(), client, "0.1")
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("paymentId")
                .asText();

        mvc.perform(get("/api/v1/payments/" + id).header("X-API-Key", API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.history.length()").value(7));

        String otherKey = "other-" + UUID.randomUUID();
        jdbc.sql("INSERT INTO merchants (id, name, api_key_hash, wallet_ref) VALUES (?, 'Other', ?, 'merchant')")
                .params(UUID.randomUUID(), Hashing.sha256Hex(otherKey))
                .update();
        mvc.perform(get("/api/v1/payments/" + id).header("X-API-Key", otherKey))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
    }

    @Test
    void parallelChargesNeverSpendMoreThanTheBalance() throws Exception {
        String client = clientWithWallet("1.0");
        List<Callable<PaymentStatus>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String key = UUID.randomUUID().toString();
            tasks.add(() ->
                    chargeClient.charge(command(key, client, "0.3")).payment().status());
        }

        List<PaymentStatus> results = runInParallel(tasks);

        assertThat(results).filteredOn(s -> s == PaymentStatus.SUCCEEDED).hasSize(3);
        assertThat(balance(client)).isEqualByComparingTo("0.1");
    }

    @Test
    void parallelRequestsWithSameKeyCreateOnePayment() throws Exception {
        String client = clientWithWallet("1.0");
        String key = UUID.randomUUID().toString();
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> chargeClient
                    .charge(command(key, client, "0.1"))
                    .payment()
                    .id()
                    .toString());
        }

        List<String> paymentIds = runInParallel(tasks);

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

    private ChargeCommand command(String key, String clientId, String amount) {
        Merchant merchant = new Merchant(new MerchantId(DEMO_MERCHANT), "Demo Shop", "merchant");
        return new ChargeCommand(merchant, key, clientId, new BigDecimal(amount), "BTC", null, null);
    }

    /** A fresh client with its own wallet, so tests do not affect each other. */
    private String clientWithWallet(String balance) {
        String clientId = "client-" + UUID.randomUUID();
        mockWallet.createWalletIfMissing(clientId, new BigDecimal(balance));
        jdbc.sql("INSERT INTO clients (id, merchant_id, external_id, wallet_ref) VALUES (?, ?, ?, ?)")
                .params(UUID.randomUUID(), DEMO_MERCHANT, clientId, clientId)
                .update();
        return clientId;
    }

    private BigDecimal balance(String walletRef) {
        return mockWallet.getBalance(walletRef, CurrencyRegistry.BTC).amount();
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
