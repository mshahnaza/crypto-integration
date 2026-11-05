package com.cryptopay.payment.adapter.in.scheduler;

import com.cryptopay.payment.application.PaymentConfirmationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Timer adapter: triggers the confirmation job every few seconds. Like the REST controller it is only an
 * entry point; it could be replaced by a message-queue consumer without changing the service.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "payment.confirmation-job-enabled", havingValue = "true", matchIfMissing = true)
public class PaymentConfirmationScheduler {

    private final PaymentConfirmationService confirmations;

    public PaymentConfirmationScheduler(PaymentConfirmationService confirmations) {
        this.confirmations = confirmations;
    }

    @Scheduled(
            fixedDelayString = "${payment.confirmation-check-interval:5s}",
            initialDelayString = "${payment.confirmation-check-interval:5s}")
    public void run() {
        confirmations.processPendingPayments();
    }
}
