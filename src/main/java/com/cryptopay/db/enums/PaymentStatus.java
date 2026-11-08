package com.cryptopay.db.enums;

/**
 * Lifecycle of a payment. Allowed transitions live in {@code PaymentStateMachine}.
 *
 * <p>Reserved for refunds (NOT implemented yet): {@code REFUND_REQUESTED -> REFUNDING -> REFUNDED},
 * entered from {@link #SUCCEEDED}. Adding them = new constants + new rows in the transition table.
 */
public enum PaymentStatus {
    CREATED("Processing"),
    CLIENT_CHECKING("Processing"),
    CLIENT_NOT_FOUND("Client not found"),
    WALLET_NOT_FOUND("Client has no crypto wallet"),
    CLIENT_DATA_REQUESTED("Processing"),
    BALANCE_CHECKING("Processing"),
    INSUFFICIENT_FUNDS("Not enough funds in the client's wallet"),
    WITHDRAWING("Transfer result is being checked, the payment will be finished automatically"),
    CONFIRMING("Money sent, waiting for blockchain confirmation"),
    SUCCEEDED("Charged successfully"),
    FAILED("Payment failed");

    private final String description;

    PaymentStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
