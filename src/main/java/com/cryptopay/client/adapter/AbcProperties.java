package com.cryptopay.client.adapter;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("abc")
public record AbcProperties(String provider, String baseUrl, Duration timeout, List<String> blockedClients) {

    public AbcProperties {
        timeout = timeout == null ? Duration.ofSeconds(3) : timeout;
        blockedClients = blockedClients == null ? List.of() : List.copyOf(blockedClients);
    }
}
