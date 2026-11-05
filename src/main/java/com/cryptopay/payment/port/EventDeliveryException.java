package com.cryptopay.payment.port;

/**
 * Delivery of an event failed.
 *
 * @see #permanent() true if retrying makes no sense (e.g. the callback URL is not allowed)
 */
public class EventDeliveryException extends RuntimeException {

    private final boolean permanent;

    public EventDeliveryException(String message, boolean permanent) {
        super(message);
        this.permanent = permanent;
    }

    public boolean permanent() {
        return permanent;
    }
}
