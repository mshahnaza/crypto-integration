package com.cryptopay.service;

import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;

/**
 * The only place where a payment status changes. Each call is one database transaction that saves
 * the new status, a history row and, for a final status, the "payment finished" outbox event.
 * Every method returns the saved payment: callers continue with the returned object.
 */
public interface PaymentStatusService {

    /** Saves a new payment in status CREATED. */
    Payment create(Payment payment);

    /** Moves to a status that needs no extra data (CLIENT_CHECKING, BALANCE_CHECKING, SUCCEEDED, ...). */
    Payment move(Payment payment, PaymentStatus target, String reason);

    /** The wallet accepted the transfer: WITHDRAWING -> CONFIRMING. */
    Payment markTransferSent(Payment payment, String txId);

    /** Ends the payment without success; the failure code decides the final status. */
    Payment fail(Payment payment, FailureCode code, String detail);
}
