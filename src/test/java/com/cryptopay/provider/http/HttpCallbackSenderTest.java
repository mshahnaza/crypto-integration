package com.cryptopay.provider.http;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.config.properties.CallbackProperties;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.exception.CallbackDeliveryException;
import com.cryptopay.provider.model.CallbackMessage;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

/** SSRF protection: in production a merchant cannot make our server call internal addresses. */
class HttpCallbackSenderTest {

    private final HttpCallbackSender productionSender =
            new HttpCallbackSender(new CallbackProperties(Duration.ofSeconds(1), false), RestClient.builder());

    private static CallbackMessage to(String url) {
        return new CallbackMessage(1L, 2L, PaymentStatus.SUCCEEDED, null, Instant.now(), url);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://127.0.0.1:8080/cb",
                "http://localhost/cb",
                "http://10.0.0.5/cb",
                "http://192.168.1.10/cb",
                "http://169.254.169.254/latest/meta-data", // cloud metadata endpoint
                "http://0.0.0.0/cb"
            })
    void privateAddressesAreRefusedPermanently(String url) {
        assertThatThrownBy(() -> productionSender.send(to(url)))
                .isInstanceOfSatisfying(CallbackDeliveryException.class, e -> {
                    if (!e.isPermanent()) {
                        throw new AssertionError("expected permanent refusal for " + url);
                    }
                });
    }

    @Test
    void nonHttpSchemesAreRefused() {
        assertThatThrownBy(() -> productionSender.send(to("ftp://example.com/x")))
                .isInstanceOf(CallbackDeliveryException.class);
    }

    @Test
    void noCallbackUrlMeansNothingToDo() {
        productionSender.send(to(null)); // must not throw
    }
}
