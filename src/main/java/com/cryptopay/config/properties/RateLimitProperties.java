package com.cryptopay.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param requestsPerMinute per merchant API key, per app instance */
@ConfigurationProperties("rate-limit")
public record RateLimitProperties(int requestsPerMinute) {

    public RateLimitProperties {
        requestsPerMinute = requestsPerMinute <= 0 ? 120 : requestsPerMinute;
    }
}
