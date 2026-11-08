package com.cryptopay.service;

import com.cryptopay.db.entity.Payment;

/** Finishes payments in the background: blockchain confirmations and recovery of stuck transfers. */
public interface PaymentConfirmationService {

    /** One pass of the background job. */
    void processPendingPayments();

    /** CONFIRMING -> SUCCEEDED once the transaction has enough confirmations. */
    Payment checkConfirmations(Payment payment, String clientWallet);
}
