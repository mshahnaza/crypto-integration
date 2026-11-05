package com.cryptopay.payment.application;

import com.cryptopay.client.domain.RegisteredClient;
import com.cryptopay.client.port.ClientRegistry;
import com.cryptopay.payment.domain.FailureCode;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.payment.port.ConcurrentPaymentUpdateException;
import com.cryptopay.payment.port.PaymentRepository;
import com.cryptopay.shared.port.ProviderUnavailableException;
import com.cryptopay.wallet.port.TransactionStatus;
import com.cryptopay.wallet.port.WalletGateway;
import java.time.Clock;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Finishes payments asynchronously, outside the HTTP request:
 * <ul>
 *   <li>CONFIRMING: waits for enough blockchain confirmations, then SUCCEEDED (or FAILED if dropped);</li>
 *   <li>WITHDRAWING for too long (transfer answer was lost): asks the wallet by our payment id whether
 *       the transfer happened, and continues or fails accordingly.</li>
 * </ul>
 * Safe with several app instances: if two instances touch the same payment, optimistic locking lets only
 * one of them win and the other simply skips it.
 */
@Service
public class PaymentConfirmationService {

    private static final Logger log = LoggerFactory.getLogger(PaymentConfirmationService.class);
    private static final int BATCH_SIZE = 50;

    private final PaymentRepository payments;
    private final ClientRegistry clients;
    private final WalletGateway wallet;
    private final PaymentProperties properties;
    private final Clock clock;

    public PaymentConfirmationService(
            PaymentRepository payments,
            ClientRegistry clients,
            WalletGateway wallet,
            PaymentProperties properties,
            Clock clock) {
        this.payments = payments;
        this.clients = clients;
        this.wallet = wallet;
        this.properties = properties;
        this.clock = clock;
    }

    /** One pass of the background job. */
    public void processPendingPayments() {
        payments.findByStatusUpdatedBefore(PaymentStatus.CONFIRMING, clock.instant(), BATCH_SIZE)
                .forEach(p ->
                        safely(p, payment -> clientWallet(payment).ifPresent(w -> checkConfirmations(payment, w))));

        payments.findByStatusUpdatedBefore(
                        PaymentStatus.WITHDRAWING, clock.instant().minus(properties.stuckAfter()), BATCH_SIZE)
                .forEach(p ->
                        safely(p, payment -> clientWallet(payment).ifPresent(w -> recoverStuckTransfer(payment, w))));
    }

    /** CONFIRMING -> SUCCEEDED once the transaction has enough confirmations. */
    public void checkConfirmations(Payment payment, String clientWallet) {
        if (payment.status() != PaymentStatus.CONFIRMING) {
            return;
        }
        String txId = payment.txId().orElseThrow();
        TransactionStatus tx;
        try {
            tx = wallet.getTransactionStatus(clientWallet, txId);
        } catch (ProviderUnavailableException e) {
            log.debug("Payment {}: cannot check confirmations now, will retry: {}", payment.id(), e.getMessage());
            return;
        }
        if (tx.dropped()) {
            payment.fail(FailureCode.TRANSACTION_DROPPED, "transaction " + txId, clock.instant());
            payments.update(payment);
        } else if (tx.confirmations() >= properties.requiredConfirmations()) {
            payment.moveTo(PaymentStatus.SUCCEEDED, tx.confirmations() + " confirmation(s)", clock.instant());
            payments.update(payment);
            log.info("Payment {} SUCCEEDED, tx {}", payment.id(), txId);
        }
    }

    /** WITHDRAWING for too long: find out in the wallet whether the money actually moved. */
    void recoverStuckTransfer(Payment payment, String clientWallet) {
        Optional<String> txId =
                wallet.findTransferByReference(clientWallet, payment.id().toString());
        if (txId.isPresent()) {
            log.info("Payment {}: lost transfer found in wallet, tx {}", payment.id(), txId.get());
            payment.markTransferSent(txId.get(), clock.instant());
            payments.update(payment);
            checkConfirmations(payment, clientWallet);
        } else {
            payment.fail(FailureCode.TRANSFER_REJECTED, "no transfer found in wallet after timeout", clock.instant());
            payments.update(payment);
        }
    }

    private Optional<String> clientWallet(Payment payment) {
        return clients.find(payment.request().merchantId(), payment.request().clientId())
                .flatMap(RegisteredClient::wallet);
    }

    private void safely(Payment payment, Consumer<Payment> action) {
        try {
            action.accept(payment);
        } catch (ConcurrentPaymentUpdateException e) {
            log.debug("Payment {} was handled by another instance", payment.id());
        } catch (ProviderUnavailableException e) {
            log.debug("Payment {}: wallet unavailable, will retry: {}", payment.id(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Payment {}: unexpected error in confirmation job", payment.id(), e);
        }
    }
}
