package com.cryptopay.provider.resilience;

import com.cryptopay.config.properties.ResilienceProperties;
import com.cryptopay.exception.ProviderUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.util.function.Supplier;

/**
 * Retry + circuit breaker for one external system (Resilience4j). Only {@link ProviderUnavailableException}
 * counts as a failure: a business answer such as "insufficient funds" neither trips the breaker nor is retried.
 */
public final class ResiliencePolicy {

    private final String name;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    public ResiliencePolicy(String name, ResilienceProperties properties) {
        this.name = name;
        this.circuitBreaker = CircuitBreaker.of(
                name,
                CircuitBreakerConfig.custom()
                        .failureRateThreshold(properties.failureRateThreshold())
                        .slidingWindowSize(properties.slidingWindowSize())
                        .minimumNumberOfCalls(properties.slidingWindowSize())
                        .waitDurationInOpenState(properties.openStateWait())
                        .recordExceptions(ProviderUnavailableException.class)
                        .build());
        this.retry = Retry.of(
                name,
                RetryConfig.custom()
                        .maxAttempts(properties.maxAttempts())
                        .waitDuration(properties.retryWait())
                        .retryExceptions(ProviderUnavailableException.class)
                        .build());
    }

    /** For calls that are safe to repeat (reads): retried, each attempt guarded by the circuit breaker. */
    public <T> T callWithRetry(Supplier<T> call) {
        return guard(Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(circuitBreaker, call)));
    }

    /** For calls that must never be repeated automatically (money transfer): circuit breaker only. */
    public <T> T callOnce(Supplier<T> call) {
        return guard(CircuitBreaker.decorateSupplier(circuitBreaker, call));
    }

    public CircuitBreaker.State state() {
        return circuitBreaker.getState();
    }

    private <T> T guard(Supplier<T> decorated) {
        try {
            return decorated.get();
        } catch (CallNotPermittedException e) {
            throw new ProviderUnavailableException(name + " temporarily unavailable", e);
        }
    }
}
