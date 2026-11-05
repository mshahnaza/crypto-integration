package com.cryptopay.payment.domain;

import com.cryptopay.merchant.domain.MerchantId;
import java.time.Instant;
import java.util.Objects;

/**
 * Domain event: a payment reached a final status (SUCCEEDED or one of the failures).
 * Delivered to the merchant as a callback today, could go to a message broker tomorrow.
 *
 * @param failureCode null when the payment succeeded
 */
public record PaymentCompleted(
        PaymentId paymentId, MerchantId merchantId, PaymentStatus status, FailureCode failureCode, Instant occurredAt) {

    public PaymentCompleted {
        Objects.requireNonNull(paymentId, "paymentId");
        Objects.requireNonNull(merchantId, "merchantId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
