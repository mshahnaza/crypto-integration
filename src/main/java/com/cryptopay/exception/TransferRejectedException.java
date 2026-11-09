package com.cryptopay.exception;

/**
 * The wallet answered and refused the transfer. Nothing was sent.
 * {@link #isNotEnoughFunds()} is true when the reason is money: the balance covered the amount but not the
 * amount plus the network fee (the fee is only known to the wallet at the moment of sending).
 */
public class TransferRejectedException extends RuntimeException {

    private final boolean notEnoughFunds;

    public TransferRejectedException(String message) {
        this(message, false);
    }

    public TransferRejectedException(String message, boolean notEnoughFunds) {
        super(message);
        this.notEnoughFunds = notEnoughFunds;
    }

    public boolean isNotEnoughFunds() {
        return notEnoughFunds;
    }
}
