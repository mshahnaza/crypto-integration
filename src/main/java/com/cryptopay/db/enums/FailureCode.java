package com.cryptopay.db.enums;

/**
 * Machine-readable reason why a payment ended without success, and the final status it leads to.
 * The same codes are returned to API callers.
 */
public enum FailureCode {
    CLIENT_NOT_FOUND(PaymentStatus.CLIENT_NOT_FOUND, "Client not found"),
    WALLET_NOT_FOUND(PaymentStatus.WALLET_NOT_FOUND, "Client has no crypto wallet"),
    CLIENT_REJECTED(PaymentStatus.FAILED, "Client was rejected by the client-data service"),
    INSUFFICIENT_FUNDS(PaymentStatus.INSUFFICIENT_FUNDS, "Not enough funds in the client's wallet"),
    PROVIDER_UNAVAILABLE(PaymentStatus.FAILED, "External service unavailable, nothing was charged"),
    TRANSFER_REJECTED(PaymentStatus.FAILED, "Wallet rejected the transfer, nothing was charged"),
    TRANSACTION_DROPPED(PaymentStatus.FAILED, "Transaction was dropped by the network"),
    PROCESSING_INTERRUPTED(PaymentStatus.FAILED, "Processing was interrupted before the transfer, nothing was charged");

    private final PaymentStatus resultingStatus;
    private final String description;

    FailureCode(PaymentStatus resultingStatus, String description) {
        this.resultingStatus = resultingStatus;
        this.description = description;
    }

    public PaymentStatus getResultingStatus() {
        return resultingStatus;
    }

    public String getDescription() {
        return description;
    }

    /** True for statuses that can only be reached with a failure code. */
    public static boolean isFailureStatus(PaymentStatus status) {
        for (FailureCode code : values()) {
            if (code.resultingStatus == status) {
                return true;
            }
        }
        return false;
    }
}
