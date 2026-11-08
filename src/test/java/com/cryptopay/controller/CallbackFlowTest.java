package com.cryptopay.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.db.entity.OutboxEvent;
import com.cryptopay.db.enums.DeliveryStatus;
import com.cryptopay.db.repository.OutboxEventRepository;
import com.cryptopay.service.CallbackService;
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
import org.springframework.test.web.servlet.MockMvc;

/** When a payment is finished the merchant's callbackUrl receives the result (via the outbox). */
@AutoConfigureMockMvc
class CallbackFlowTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    CallbackService callbackService;

    @Autowired
    OutboxEventRepository outboxRepository;

    @Autowired
    ObjectMapper json;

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
        callbackService.relayDueEvents(); // drain events left by other tests
        received.clear();
    }

    @AfterEach
    void stop() {
        merchant.stop(0);
    }

    @Test
    void finishedPaymentIsPostedToCallbackUrl() throws Exception {
        long paymentId = charge("bob", callbackUrl()); // bob -> INSUFFICIENT_FUNDS, a final status

        assertThat(callbackService.relayDueEvents()).isGreaterThanOrEqualTo(1);

        assertThat(received).hasSize(1);
        JsonNode body = json.readTree(received.getFirst());
        assertThat(body.get("paymentId").asLong()).isEqualTo(paymentId);
        assertThat(body.get("status").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(body.get("failureCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(event(paymentId).getDeliveryStatus()).isEqualTo(DeliveryStatus.SENT);

        callbackService.relayDueEvents();
        assertThat(received).hasSize(1); // delivered once, not again
    }

    @Test
    void failedCallbackIsRetriedLaterNotLost() throws Exception {
        answerStatus = 500;
        long paymentId = charge("carol", callbackUrl());

        callbackService.relayDueEvents();

        assertThat(received).hasSize(1);
        assertThat(event(paymentId).getDeliveryStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(event(paymentId).getAttempts()).isEqualTo(1);
    }

    @Test
    void invalidCallbackUrlIsRejectedUpFront() throws Exception {
        mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", API_KEY)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"bob\",\"amount\":0.1,\"currency\":\"BTC\","
                                + "\"callbackUrl\":\"file:///etc/passwd\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("VALIDATION_ERROR"));
    }

    private String callbackUrl() {
        return "http://127.0.0.1:" + merchant.getAddress().getPort() + "/cb";
    }

    private OutboxEvent event(long paymentId) {
        return outboxRepository.findByPaymentIdAndDeletedFalse(paymentId).getFirst();
    }

    private long charge(String clientId, String callbackUrl) throws Exception {
        String response = mvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", API_KEY)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + clientId + "\",\"amount\":0.1,\"currency\":\"BTC\","
                                + "\"callbackUrl\":\"" + callbackUrl + "\"}"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(response).at("/result/id").asLong();
    }
}
