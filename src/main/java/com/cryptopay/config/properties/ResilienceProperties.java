package com.cryptopay.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxAttempts          attempts for safe (read-only) calls, including the first one
 * @param retryWait            pause between attempts
 * @param failureRateThreshold percent of failed calls that opens the circuit
 * @param slidingWindowSize    number of recent calls the failure rate is computed on
 * @param openStateWait        how long an open circuit rejects calls before trying again
 */
@ConfigurationProperties("resilience")
public record ResilienceProperties(
        int maxAttempts,
        Duration retryWait,
        float failureRateThreshold,
        int slidingWindowSize,
        Duration openStateWait) {

    public ResilienceProperties {
        maxAttempts = maxAttempts <= 0 ? 3 : maxAttempts;
        retryWait = retryWait == null ? Duration.ofMillis(200) : retryWait;
        failureRateThreshold = failureRateThreshold <= 0 ? 50 : failureRateThreshold;
        slidingWindowSize = slidingWindowSize <= 0 ? 10 : slidingWindowSize;
        openStateWait = openStateWait == null ? Duration.ofSeconds(30) : openStateWait;
    }
}
