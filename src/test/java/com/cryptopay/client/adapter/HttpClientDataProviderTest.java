package com.cryptopay.client.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.client.domain.ClientData.ClientStatus;
import com.cryptopay.client.domain.ClientId;
import com.cryptopay.shared.port.ProviderUnavailableException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** The HTTP adapter for an external client-data service against a tiny local HTTP server that plays the external service. */
class HttpClientDataProviderTest {

    private HttpServer service;
    private HttpClientDataProvider provider;

    @BeforeEach
    void startFakeService() throws IOException {
        service = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        service.createContext("/clients/", exchange -> {
            String id = exchange.getRequestURI().getPath().substring("/clients/".length());
            int status;
            String body = "";
            boolean authorized = "s3cret".equals(exchange.getRequestHeaders().getFirst("X-Service-Key"));
            switch (authorized ? id : "unauthorized") {
                case "unauthorized" -> status = 401;
                case "alice" -> {
                    status = 200;
                    body = "{\"id\":\"alice\",\"fullName\":\"Alice A\",\"status\":\"ACTIVE\"}";
                }
                case "dave" -> {
                    status = 200;
                    body = "{\"id\":\"dave\",\"fullName\":\"Dave D\",\"status\":\"BLOCKED\"}";
                }
                case "broken" -> status = 500;
                case "slow" -> {
                    sleep(1500);
                    status = 200;
                }
                default -> status = 404;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        service.start();
        ClientDataProperties properties = new ClientDataProperties(
                "http",
                "http://127.0.0.1:" + service.getAddress().getPort(),
                "s3cret",
                Duration.ofMillis(500),
                List.of());
        provider = new HttpClientDataProvider(properties, RestClient.builder());
    }

    @AfterEach
    void stop() {
        service.stop(0);
    }

    @Test
    void readsActiveAndBlockedClients() {
        assertThat(provider.getClientData(new ClientId("alice")))
                .hasValueSatisfying(d -> assertThat(d.status()).isEqualTo(ClientStatus.ACTIVE));
        assertThat(provider.getClientData(new ClientId("dave")))
                .hasValueSatisfying(d -> assertThat(d.isActive()).isFalse());
    }

    @Test
    void unknownClientIsEmpty() {
        assertThat(provider.getClientData(new ClientId("nobody"))).isEmpty();
    }

    @Test
    void serverErrorAndTimeoutBecomeProviderUnavailableWithSafeMessage() {
        assertThatThrownBy(() -> provider.getClientData(new ClientId("broken")))
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("client-data service unavailable");
        assertThatThrownBy(() -> provider.getClientData(new ClientId("slow")))
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("client-data service unavailable");
    }

    @Test
    void serviceDownBecomesProviderUnavailable() {
        service.stop(0);

        assertThatThrownBy(() -> provider.getClientData(new ClientId("alice")))
                .isInstanceOf(ProviderUnavailableException.class);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
