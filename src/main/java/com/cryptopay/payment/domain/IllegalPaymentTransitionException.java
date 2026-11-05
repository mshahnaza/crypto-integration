package com.cryptopay.payment.domain;

import com.cryptopay.shared.domain.DomainException;

/** A transition that the state machine does not allow. Signals a programming error, never a client error. */
public class IllegalPaymentTransitionException extends DomainException {

    public IllegalPaymentTransitionException(PaymentStatus from, PaymentStatus to) {
        super("Payment transition " + from + " -> " + to + " is not allowed");
    }

    public IllegalPaymentTransitionException(String message) {
        super(message);
    }
}
