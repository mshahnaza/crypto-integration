package com.cryptopay.payment.application;

import com.cryptopay.payment.domain.PaymentId;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(PaymentId id) {
        super("Payment " + id + " not found");
    }
}
