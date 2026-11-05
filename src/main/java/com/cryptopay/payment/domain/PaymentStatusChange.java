package com.cryptopay.payment.domain;

import java.time.Instant;
import java.util.Objects;

/** One row of the payment audit trail. {@code from} is null only for the initial CREATED entry. */
public record PaymentStatusChange(PaymentStatus from, PaymentStatus to, String reason, Instant at) {

    public PaymentStatusChange {
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(at, "at");
    }
}
