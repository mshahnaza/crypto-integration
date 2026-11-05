package com.cryptopay.payment.adapter.out.callback;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.PaymentCompleted;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.payment.port.EventDeliveryException;
import com.cryptopay.payment.port.OutboxMessage;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

/** SSRF protection: in production a merchant cannot make our server call internal addresses. */
class HttpCallbackPublisherTest {

    private final HttpCallbackPublisher productionPublisher =
            new HttpCallbackPublisher(new CallbackProperties(Duration.ofSeconds(1), false), RestClient.builder());

    private static OutboxMessage to(String url) {
        PaymentCompleted event = new PaymentCompleted(
                PaymentId.newId(), new MerchantId(UUID.randomUUID()), PaymentStatus.SUCCEEDED, null, Instant.now());
        return new OutboxMessage(UUID.randomUUID(), event, url, 0);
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
        assertThatThrownBy(() -> productionPublisher.publish(to(url)))
                .isInstanceOfSatisfying(EventDeliveryException.class, e -> {
                    if (!e.permanent()) {
                        throw new AssertionError("expected permanent refusal for " + url);
                    }
                });
    }

    @Test
    void nonHttpSchemesAreRefused() {
        assertThatThrownBy(() -> productionPublisher.publish(to("ftp://example.com/x")))
                .isInstanceOf(EventDeliveryException.class);
    }

    @Test
    void noCallbackUrlMeansNothingToDo() {
        productionPublisher.publish(to(null)); // must not throw
    }
}
