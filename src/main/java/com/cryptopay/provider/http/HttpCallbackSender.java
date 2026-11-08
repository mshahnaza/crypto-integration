package com.cryptopay.provider.http;

import com.cryptopay.config.properties.CallbackProperties;
import com.cryptopay.exception.CallbackDeliveryException;
import com.cryptopay.provider.CallbackSender;
import com.cryptopay.provider.model.CallbackMessage;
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
public class HttpCallbackSender implements CallbackSender {

    private final RestClient restClient;
    private final CallbackProperties properties;

    public HttpCallbackSender(CallbackProperties properties, RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeout());
        factory.setReadTimeout(properties.timeout());
        this.restClient = builder.requestFactory(factory).build();
        this.properties = properties;
    }

    @Override
    public void send(CallbackMessage message) {
        if (message.callbackUrl() == null) {
            return; // merchant did not ask for a callback; nothing to deliver
        }
        URI uri = allowedTarget(message.callbackUrl());
        CallbackBody body = new CallbackBody(
                message.paymentId(),
                message.status().name(),
                message.failureCode() == null ? null : message.failureCode().name(),
                message.occurredAt());
        try {
            restClient
                    .post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Event-Id", String.valueOf(message.eventId()))
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new CallbackDeliveryException(
                    "callback failed: " + e.getClass().getSimpleName(), false);
        }
    }

    /** SSRF protection: only http(s) and, in production, only public addresses. */
    private URI allowedTarget(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new CallbackDeliveryException("invalid callback URL", true);
        }
        String scheme = uri.getScheme();
        if (uri.getHost() == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new CallbackDeliveryException("callback URL must be http(s) with a host", true);
        }
        if (!properties.allowPrivateNetwork()) {
            try {
                for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                    if (address.isLoopbackAddress()
                            || address.isSiteLocalAddress()
                            || address.isLinkLocalAddress()
                            || address.isAnyLocalAddress()) {
                        throw new CallbackDeliveryException("callback URL points to a private network", true);
                    }
                }
            } catch (UnknownHostException e) {
                throw new CallbackDeliveryException("callback host cannot be resolved", false);
            }
        }
        return uri;
    }

    /** JSON sent to the merchant. */
    record CallbackBody(Long paymentId, String status, String failureCode, Instant occurredAt) {}
}
