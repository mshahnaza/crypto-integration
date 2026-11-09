package com.cryptopay.service.impl;

import com.cryptopay.config.properties.PaymentProperties;
import com.cryptopay.db.entity.Client;
import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.db.repository.PaymentRepository;
import com.cryptopay.exception.ProviderUnavailableException;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.model.TransactionStatus;
import com.cryptopay.service.ClientService;
import com.cryptopay.service.PaymentConfirmationService;
import com.cryptopay.service.PaymentStatusService;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Finishes payments outside the HTTP request:
 * <ul>
 *   <li>CONFIRMING: waits for enough blockchain confirmations, then SUCCEEDED (or FAILED if dropped);</li>
 *   <li>WITHDRAWING for too long (the transfer answer was lost): asks the wallet by our payment id whether
 *       the transfer happened, and continues or fails accordingly.</li>
 * </ul>
 * Safe with several app instances: if two instances touch the same payment, optimistic locking lets only
 * one of them win and the other simply skips it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentConfirmationServiceImpl implements PaymentConfirmationService {

    private static final int BATCH_SIZE = 50;
    /** Steps before the transfer: if a payment stays here too long, the app stopped; no money was moved. */
    static final Set<PaymentStatus> BEFORE_TRANSFER = EnumSet.of(
            PaymentStatus.CREATED,
            PaymentStatus.CLIENT_CHECKING,
            PaymentStatus.CLIENT_DATA_REQUESTED,
            PaymentStatus.BALANCE_CHECKING);

    private final PaymentRepository paymentRepository;
    private final PaymentStatusService statusService;
    private final ClientService clientService;
    private final WalletProvider walletProvider;
    private final PaymentProperties properties;
    private final Clock clock;

    @Override
    public void processPendingPayments() {
        Instant now = clock.instant();
        forEach(dueIn(PaymentStatus.CONFIRMING, now), this::checkConfirmations);
        forEach(dueIn(PaymentStatus.WITHDRAWING, now.minus(properties.stuckAfter())), this::recoverStuckTransfer);
        closeInterrupted(now.minus(properties.stuckAfter()));
    }

    /**
     * A payment still in a step before the transfer after the timeout was interrupted (e.g. the app restarted).
     * The money was never sent, so it is safe to end it as FAILED.
     */
    private void closeInterrupted(Instant updatedBefore) {
        List<Payment> interrupted = paymentRepository.findByStatusInAndUpdatedAtLessThanEqualAndDeletedFalse(
                BEFORE_TRANSFER, updatedBefore, PageRequest.of(0, BATCH_SIZE, Sort.by("updatedAt")));
        for (Payment payment : interrupted) {
            try {
                statusService.fail(
                        payment, FailureCode.PROCESSING_INTERRUPTED, "still " + payment.getStatus() + " after timeout");
            } catch (OptimisticLockingFailureException e) {
                log.debug("Payment {} was handled by another instance", payment.getId());
            }
        }
    }

    @Override
    public Payment checkConfirmations(Payment payment, String clientWallet) {
        if (payment.getStatus() != PaymentStatus.CONFIRMING) {
            return payment;
        }
        TransactionStatus tx;
        try {
            tx = walletProvider.getTransactionStatus(clientWallet, payment.getTxId());
        } catch (ProviderUnavailableException e) {
            log.debug("Payment {}: cannot check confirmations now, will retry: {}", payment.getId(), e.getMessage());
            return payment;
        }
        if (tx.dropped()) {
            return statusService.fail(payment, FailureCode.TRANSACTION_DROPPED, "transaction " + payment.getTxId());
        }
        if (tx.confirmations() >= properties.requiredConfirmations()) {
            Payment succeeded =
                    statusService.move(payment, PaymentStatus.SUCCEEDED, tx.confirmations() + " confirmation(s)");
            log.info("Payment {} SUCCEEDED, tx {}", payment.getId(), payment.getTxId());
            return succeeded;
        }
        return payment;
    }

    /** WITHDRAWING for too long: find out in the wallet whether the money actually moved. */
    void recoverStuckTransfer(Payment payment, String clientWallet) {
        Optional<String> txId = walletProvider.findTransferByReference(clientWallet, String.valueOf(payment.getId()));
        if (txId.isPresent()) {
            log.info("Payment {}: lost transfer found in wallet, tx {}", payment.getId(), txId.get());
            checkConfirmations(statusService.markTransferSent(payment, txId.get()), clientWallet);
        } else {
            statusService.fail(payment, FailureCode.TRANSFER_REJECTED, "no transfer found in wallet after timeout");
        }
    }

    private List<Payment> dueIn(PaymentStatus status, Instant updatedBefore) {
        return paymentRepository.findByStatusAndUpdatedAtLessThanEqualAndDeletedFalse(
                status, updatedBefore, PageRequest.of(0, BATCH_SIZE, Sort.by("updatedAt")));
    }

    /** Runs the action for each payment that still has a client wallet; one failure does not stop the others. */
    private void forEach(List<Payment> payments, BiConsumer<Payment, String> action) {
        for (Payment payment : payments) {
            try {
                clientWallet(payment).ifPresent(wallet -> action.accept(payment, wallet));
            } catch (OptimisticLockingFailureException e) {
                log.debug("Payment {} was handled by another instance", payment.getId());
            } catch (ProviderUnavailableException e) {
                log.debug("Payment {}: wallet unavailable, will retry: {}", payment.getId(), e.getMessage());
            } catch (RuntimeException e) {
                log.error("Payment {}: unexpected error in confirmation job", payment.getId(), e);
            }
        }
    }

    private Optional<String> clientWallet(Payment payment) {
        return clientService
                .findClient(payment.getMerchant().getId(), payment.getClientId())
                .map(Client::getWalletRef);
    }
}
