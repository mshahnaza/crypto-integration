package com.cryptopay.service.impl;

import com.cryptopay.db.entity.OutboxEvent;
import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.entity.PaymentStatusHistory;
import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.db.repository.OutboxEventRepository;
import com.cryptopay.db.repository.PaymentRepository;
import com.cryptopay.db.repository.PaymentStatusHistoryRepository;
import com.cryptopay.exception.IllegalPaymentTransitionException;
import com.cryptopay.service.PaymentStateMachine;
import com.cryptopay.service.PaymentStatusService;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every status change is checked by {@link PaymentStateMachine} and saved in ONE transaction together with
 * its history row and (for a final status) the outbox event, so the audit trail and the merchant callback
 * can never be lost. The payment has a version column: an outdated copy can never overwrite newer data.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentStatusServiceImpl implements PaymentStatusService {

    private final PaymentRepository paymentRepository;
    private final PaymentStatusHistoryRepository historyRepository;
    private final OutboxEventRepository outboxRepository;
    private final PaymentStateMachine stateMachine;
    private final Clock clock;

    // ========== CREATE ==========
    @Override
    @Transactional
    public Payment create(Payment payment) {
        payment.setStatus(PaymentStatus.CREATED);
        Payment saved = paymentRepository.saveAndFlush(payment);
        historyRepository.save(history(saved, null, PaymentStatus.CREATED, "payment created"));
        log.info(
                "Payment {} created: {} {} from client {}",
                saved.getId(),
                saved.getAmount().toPlainString(),
                saved.getCurrency(),
                saved.getClientId());
        return saved;
    }

    // ========== STATUS CHANGES ==========
    @Override
    @Transactional
    public Payment move(Payment payment, PaymentStatus target, String reason) {
        if (FailureCode.isFailureStatus(target)) {
            throw new IllegalPaymentTransitionException("Use fail(FailureCode, ...) to move to " + target);
        }
        if (target == PaymentStatus.CONFIRMING) {
            throw new IllegalPaymentTransitionException("Use markTransferSent(txId) to move to CONFIRMING");
        }
        return apply(payment, target, reason);
    }

    @Override
    @Transactional
    public Payment markTransferSent(Payment payment, String txId) {
        if (txId == null || txId.isBlank()) {
            throw new IllegalPaymentTransitionException("Transaction id is required to move to CONFIRMING");
        }
        payment.setTxId(txId);
        return apply(payment, PaymentStatus.CONFIRMING, "transfer sent, tx " + txId);
    }

    @Override
    @Transactional
    public Payment fail(Payment payment, FailureCode code, String detail) {
        Objects.requireNonNull(code, "code");
        payment.setFailureCode(code);
        String reason = detail == null || detail.isBlank() ? code.name() : code.name() + ": " + detail;
        Payment saved = apply(payment, code.getResultingStatus(), reason);
        log.info("Payment {} ended with {}", saved.getId(), code);
        return saved;
    }

    private Payment apply(Payment payment, PaymentStatus target, String reason) {
        PaymentStatus from = payment.getStatus();
        stateMachine.assertTransition(from, target);
        payment.setStatus(target);
        Payment saved = paymentRepository.saveAndFlush(payment); // fails if someone changed it meanwhile
        historyRepository.save(history(saved, from, target, reason));
        log.info("Payment {}: {} -> {} ({})", saved.getId(), from, target, reason);
        if (stateMachine.isTerminal(target)) {
            outboxRepository.save(completedEvent(saved));
        }
        return saved;
    }

    private static PaymentStatusHistory history(Payment payment, PaymentStatus from, PaymentStatus to, String reason) {
        return PaymentStatusHistory.builder()
                .payment(payment)
                .fromStatus(from)
                .toStatus(to)
                .reason(reason)
                .build();
    }

    private OutboxEvent completedEvent(Payment payment) {
        Instant now = clock.instant();
        return OutboxEvent.builder()
                .paymentId(payment.getId())
                .merchantId(payment.getMerchant().getId())
                .eventType(OutboxEvent.PAYMENT_COMPLETED)
                .paymentStatus(payment.getStatus())
                .failureCode(payment.getFailureCode())
                .callbackUrl(payment.getCallbackUrl())
                .occurredAt(now)
                .nextAttemptAt(now)
                .build();
    }
}
