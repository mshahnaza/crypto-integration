package com.cryptopay.payment.port;

/**
 * Another instance or thread saved a newer version of the payment first (optimistic locking).
 * Defined here, next to the port, so use cases do not depend on a persistence framework's exception.
 */
public class ConcurrentPaymentUpdateException extends RuntimeException {

    public ConcurrentPaymentUpdateException(String message) {
        super(message);
    }
}
