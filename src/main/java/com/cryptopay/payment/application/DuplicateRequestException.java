package com.cryptopay.payment.application;

/** The Idempotency-Key was already used for a request with different content. */
public class DuplicateRequestException extends RuntimeException {

    public DuplicateRequestException(String idempotencyKey) {
        super("Idempotency-Key '" + idempotencyKey + "' was already used with a different request body");
    }
}
