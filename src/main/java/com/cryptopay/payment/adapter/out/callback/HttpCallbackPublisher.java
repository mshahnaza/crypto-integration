package com.cryptopay.payment.adapter.out.callback;

import com.cryptopay.payment.domain.PaymentCompleted;
import com.cryptopay.payment.port.EventDeliveryException;
import com.cryptopay.payment.port.OutboxMessage;
import com.cryptopay.payment.port.PaymentEventPublisher;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Sends {@code POST callbackUrl} with the payment result when a payment is finished. */
@Component
class HttpCallbackPublisher implements PaymentEventPublisher {

    private final RestClient restClient;
    private final CallbackProperties properties;

    HttpCallbackPublisher(CallbackProperties properties, RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeout());
        factory.setReadTimeout(properties.timeout());
        this.restClient = builder.requestFactory(factory).build();
        this.properties = properties;
    }

    @Override
    public void publish(OutboxMessage message) {
        if (message.callbackUrl() == null) {
            return; // merchant did not ask for a callback; nothing to deliver
        }
        URI uri = allowedTarget(message.callbackUrl());
        PaymentCompleted event = message.event();
        CallbackBody body = new CallbackBody(
                event.paymentId().toString(),
                event.status().name(),
                event.failureCode() == null ? null : event.failureCode().name(),
                event.occurredAt());
        try {
            restClient
                    .post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Event-Id", message.id().toString())
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new EventDeliveryException("callback failed: " + e.getClass().getSimpleName(), false);
        }
    }

    /** SSRF protection: only http(s) and, in production, only public addresses. */
    private URI allowedTarget(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new EventDeliveryException("invalid callback URL", true);
        }
        String scheme = uri.getScheme();
        if (uri.getHost() == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new EventDeliveryException("callback URL must be http(s) with a host", true);
        }
        if (!properties.allowPrivateNetwork()) {
            try {
                for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                    if (address.isLoopbackAddress()
                            || address.isSiteLocalAddress()
                            || address.isLinkLocalAddress()
                            || address.isAnyLocalAddress()) {
                        throw new EventDeliveryException("callback URL points to a private network", true);
                    }
                }
            } catch (UnknownHostException e) {
                throw new EventDeliveryException("callback host cannot be resolved", false);
            }
        }
        return uri;
    }

    /** JSON sent to the merchant. */
    record CallbackBody(String paymentId, String status, String failureCode, Instant occurredAt) {}
}
