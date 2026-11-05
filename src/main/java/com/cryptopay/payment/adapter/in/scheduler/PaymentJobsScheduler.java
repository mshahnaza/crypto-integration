package com.cryptopay.payment.adapter.in.scheduler;

import com.cryptopay.payment.application.OutboxRelayService;
import com.cryptopay.payment.application.PaymentConfirmationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Timer adapter: starts the background jobs every few seconds. Like the REST controller it is only an
 * entry point; it could be replaced by a message-queue consumer without changing the services.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "payment.confirmation-job-enabled", havingValue = "true", matchIfMissing = true)
public class PaymentJobsScheduler {

    private final PaymentConfirmationService confirmations;
    private final OutboxRelayService outboxRelay;

    public PaymentJobsScheduler(PaymentConfirmationService confirmations, OutboxRelayService outboxRelay) {
        this.confirmations = confirmations;
        this.outboxRelay = outboxRelay;
    }

    /** CONFIRMING -> SUCCEEDED, and recovery of payments stuck in WITHDRAWING. */
    @Scheduled(
            fixedDelayString = "${payment.confirmation-check-interval:5s}",
            initialDelayString = "${payment.confirmation-check-interval:5s}")
    public void confirmPayments() {
        confirmations.processPendingPayments();
    }

    /** Delivers callbacks of finished payments. */
    @Scheduled(
            fixedDelayString = "${callbacks.relay-interval:3s}",
            initialDelayString = "${callbacks.relay-interval:3s}")
    public void deliverCallbacks() {
        outboxRelay.relayDueEvents();
    }
}
