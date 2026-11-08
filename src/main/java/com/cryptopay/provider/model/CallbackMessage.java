package com.cryptopay.provider.model;

import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;
import java.time.Instant;

/**
 * "Payment finished" notification for a merchant.
 *
 * @param eventId     unique id, sent as X-Event-Id so the merchant can ignore duplicates
 * @param callbackUrl null = the merchant did not ask for a callback
 */
public record CallbackMessage(
        Long eventId,
        Long paymentId,
        PaymentStatus status,
        FailureCode failureCode,
        Instant occurredAt,
        String callbackUrl) {}
