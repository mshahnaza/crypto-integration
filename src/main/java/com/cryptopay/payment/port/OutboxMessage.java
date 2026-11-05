package com.cryptopay.payment.port;

import com.cryptopay.payment.domain.PaymentCompleted;
import java.util.UUID;

/**
 * One event waiting in the outbox.
 *
 * @param callbackUrl where the merchant wants to be notified; null = merchant did not ask for a callback
 * @param attempts    delivery attempts made so far
 */
public record OutboxMessage(UUID id, PaymentCompleted event, String callbackUrl, int attempts) {}
