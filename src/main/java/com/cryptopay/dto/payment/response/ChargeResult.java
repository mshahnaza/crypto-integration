package com.cryptopay.dto.payment.response;

/**
 * Result of a charge.
 *
 * @param replayed true if the same Idempotency-Key was already used: the stored payment is returned and
 *                 nothing is charged again
 */
public record ChargeResult(PaymentResponse payment, boolean replayed) {}
