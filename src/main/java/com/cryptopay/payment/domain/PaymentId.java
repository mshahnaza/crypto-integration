package com.cryptopay.payment.domain;

import java.util.Objects;
import java.util.UUID;

/** Payment identifier. Also used as the transfer reference in the wallet, so a lost response can be traced. */
public record PaymentId(UUID value) {

    public PaymentId {
        Objects.requireNonNull(value, "paymentId");
    }

    public static PaymentId newId() {
        return new PaymentId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
