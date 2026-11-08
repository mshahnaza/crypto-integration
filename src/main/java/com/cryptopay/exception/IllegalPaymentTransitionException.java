package com.cryptopay.exception;

import com.cryptopay.db.enums.PaymentStatus;

/** A status change that the payment state diagram does not allow. Always a programming error. */
public class IllegalPaymentTransitionException extends RuntimeException {

    public IllegalPaymentTransitionException(PaymentStatus from, PaymentStatus to) {
        super("Illegal payment status transition " + from + " -> " + to);
    }

    public IllegalPaymentTransitionException(String message) {
        super(message);
    }
}
