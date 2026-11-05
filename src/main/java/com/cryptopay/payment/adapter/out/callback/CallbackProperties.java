package com.cryptopay.payment.adapter.out.callback;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param allowPrivateNetwork if false (production), callbacks to localhost / private / link-local addresses
 *                            are refused, so a merchant cannot make our server call internal services (SSRF)
 */
@ConfigurationProperties("callbacks")
public record CallbackProperties(Duration timeout, boolean allowPrivateNetwork) {

    public CallbackProperties {
        timeout = timeout == null ? Duration.ofSeconds(3) : timeout;
    }
}
