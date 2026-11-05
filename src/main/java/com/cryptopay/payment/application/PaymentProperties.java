package com.cryptopay.payment.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param requiredConfirmations blocks needed before a payment counts as SUCCEEDED
 * @param stuckAfter            how long a payment may stay in WITHDRAWING before the wallet is asked directly
 */
@ConfigurationProperties("payment")
public record PaymentProperties(int requiredConfirmations, Duration stuckAfter) {

    public PaymentProperties {
        requiredConfirmations = Math.max(0, requiredConfirmations);
        stuckAfter = stuckAfter == null ? Duration.ofMinutes(2) : stuckAfter;
    }
}
