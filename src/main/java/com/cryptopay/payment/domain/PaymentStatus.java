package com.cryptopay.payment.domain;

/**
 * Lifecycle of a payment request. Allowed transitions live in {@link PaymentStateMachine}.
 *
 * <p>Reserved for refunds (NOT implemented yet): {@code REFUND_REQUESTED -> REFUNDING -> REFUNDED},
 * entered from {@link #SUCCEEDED}. Adding them = new constants + new rows in the transition table +
 * a new use case; existing transitions stay unchanged.
 */
public enum PaymentStatus {
    CREATED,
    CLIENT_CHECKING,
    CLIENT_NOT_FOUND,
    WALLET_NOT_FOUND,
    CLIENT_DATA_REQUESTED,
    BALANCE_CHECKING,
    INSUFFICIENT_FUNDS,
    WITHDRAWING,
    CONFIRMING,
    SUCCEEDED,
    FAILED
}
