package com.cryptopay.scheduler;

import com.cryptopay.service.CallbackService;
import com.cryptopay.service.PaymentConfirmationService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Starts the background jobs every few seconds. Like the controller it is only an entry point:
 * it could be replaced by a message-queue consumer without changing the services.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "payment.confirmation-job-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class PaymentJobsScheduler {

    private final PaymentConfirmationService confirmationService;
    private final CallbackService callbackService;

    /** CONFIRMING -> SUCCEEDED, and recovery of payments stuck in WITHDRAWING. */
    @Scheduled(
            fixedDelayString = "${payment.confirmation-check-interval:5s}",
            initialDelayString = "${payment.confirmation-check-interval:5s}")
    public void confirmPayments() {
        confirmationService.processPendingPayments();
    }

    /** Delivers callbacks of finished payments. */
    @Scheduled(
            fixedDelayString = "${callbacks.relay-interval:3s}",
            initialDelayString = "${callbacks.relay-interval:3s}")
    public void deliverCallbacks() {
        callbackService.relayDueEvents();
    }
}
