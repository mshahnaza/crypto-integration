package com.cryptopay.payment.domain;

/**
 * Machine-readable reason why a payment ended without success, and the final status it leads to.
 * The same codes are returned to API callers.
 */
public enum FailureCode {
    CLIENT_NOT_FOUND(PaymentStatus.CLIENT_NOT_FOUND),
    WALLET_NOT_FOUND(PaymentStatus.WALLET_NOT_FOUND),
    CLIENT_REJECTED(PaymentStatus.FAILED),
    INSUFFICIENT_FUNDS(PaymentStatus.INSUFFICIENT_FUNDS),
    PROVIDER_UNAVAILABLE(PaymentStatus.FAILED),
    TRANSFER_REJECTED(PaymentStatus.FAILED),
    TRANSACTION_DROPPED(PaymentStatus.FAILED);

    private final PaymentStatus resultingStatus;

    FailureCode(PaymentStatus resultingStatus) {
        this.resultingStatus = resultingStatus;
    }

    public PaymentStatus resultingStatus() {
        return resultingStatus;
    }

    /** True for statuses that can only be reached through {@link Payment#fail}. */
    public static boolean isFailureStatus(PaymentStatus status) {
        for (FailureCode code : values()) {
            if (code.resultingStatus == status) {
                return true;
            }
        }
        return false;
    }
}
