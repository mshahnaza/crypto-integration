package com.cryptopay.exception;

/**
 * A merchant callback could not be delivered. {@link #isPermanent()} is true when retrying makes no sense
 * (e.g. the callback URL points to a private network).
 */
public class CallbackDeliveryException extends RuntimeException {

    private final boolean permanent;

    public CallbackDeliveryException(String message, boolean permanent) {
        super(message);
        this.permanent = permanent;
    }

    public boolean isPermanent() {
        return permanent;
    }
}
