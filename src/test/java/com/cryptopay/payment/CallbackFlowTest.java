package com.cryptopay.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.payment.application.OutboxRelayService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/** FR-12: when a payment is finished the merchant's callbackUrl receives the result (via the outbox). */
@AutoConfigureMockMvc
class CallbackFlowTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    OutboxRelayService relay;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcClient jdbc;

    private HttpServer merchant;
    private final List<String> received = new CopyOnWriteArrayList<>();
    private volatile int answerStatus = 200;

    @BeforeEach
    void startMerchantServer() throws IOException {
        merchant = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        merchant.createContext("/cb", exchange -> {
            received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(answerStatus, -1);
            exchange.close();
        });
        merchant.start();
        relay.relayDueEvents(); // drain events left by other tests
        received.clear();
    }

    @AfterEach
    void stop() {
        merchant.stop(0);
    }

    @Test
    void finishedPaymentIsPostedToCallbackUrl() throws Exception {
        String paymentId = charge("bob", callbackUrl()); // bob -> INSUFFICIENT_FUNDS, a final status

        assertThat(relay.relayDueEvents()).isGreaterThanOrEqualTo(1);

        assertThat(received).hasSize(1);
        JsonNode body = json.readTree(received.getFirst());
        assertThat(body.get("paymentId").asText()).isEqualTo(paymentId);
        assertThat(body.get("status").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(body.get("failureCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(deliveryStatus(paymentId)).isEqualTo("SENT");

        relay.relayDueEvents();
        assertThat(received).hasSize(1); // delivered once, not again
    }

    @Test
    void failedCallbackIsRetriedLaterNotLost() throws Exception {
        answerStatus = 500;
        String paymentId = charge("carol", callbackUrl());

        relay.relayDueEvents();

        assertThat(received).hasSize(1);
        assertThat(deliveryStatus(paymentId)).isEqualTo("PENDING");
        assertThat(jdbc.sql("SELECT attempts FROM outbox_events WHERE payment_id = ?")
                        .param(UUID.fromString(paymentId))
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void invalidCallbackUrlIsRejectedUpFront() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", "test-key")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"bob\",\"amount\":0.1,\"currency\":\"BTC\","
                                + "\"callbackUrl\":\"file:///etc/passwd\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void recentPaymentsAreListedNewestFirst() throws Exception {
        String first = charge("bob", null);
        String second = charge("bob", null);

        mvc.perform(get("/api/v1/payments?limit=2").header("X-API-Key", "test-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].paymentId").value(second))
                .andExpect(jsonPath("$[1].paymentId").value(first));
    }

    private String callbackUrl() {
        return "http://127.0.0.1:" + merchant.getAddress().getPort() + "/cb";
    }

    private String charge(String clientId, String callbackUrl) throws Exception {
        String callback = callbackUrl == null ? "" : ",\"callbackUrl\":\"" + callbackUrl + "\"";
        String response = mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", "test-key")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + clientId + "\",\"amount\":0.1,\"currency\":\"BTC\"" + callback
                                + "}"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(response).get("paymentId").asText();
    }

    private String deliveryStatus(String paymentId) {
        return jdbc.sql("SELECT delivery_status FROM outbox_events WHERE payment_id = ?")
                .param(UUID.fromString(paymentId))
                .query(String.class)
                .single();
    }
}
