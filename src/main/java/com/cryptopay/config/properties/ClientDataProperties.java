package com.cryptopay.config.properties;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * External client-data service ("ABC").
 *
 * @param provider       http (the real separate service) | mock (in-process stand-in for tests)
 * @param apiKey         key sent in X-Service-Key to the external service
 * @param blockedClients used by the mock only
 */
@ConfigurationProperties("client-data")
public record ClientDataProperties(
        String provider, String baseUrl, String apiKey, Duration timeout, List<String> blockedClients) {

    public ClientDataProperties {
        timeout = timeout == null ? Duration.ofSeconds(3) : timeout;
        blockedClients = blockedClients == null ? List.of() : List.copyOf(blockedClients);
    }
}
