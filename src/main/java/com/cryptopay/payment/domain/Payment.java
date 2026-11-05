package com.cryptopay.payment.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Aggregate root of a charge. All status changes go through this class, are validated by
 * {@link PaymentStateMachine} and recorded in the history, so the audit trail can never miss a step.
 *
 * <p>Plain Java on purpose (no JPA/Spring): persistence adapters map it to tables.
 */
public final class Payment {

    private static final PaymentStateMachine STATE_MACHINE = PaymentStateMachine.STANDARD;

    private final PaymentId id;
    private final ChargeRequest request;
    private final Instant createdAt;
    private final List<PaymentStatusChange> history;
    /** Events raised since the last save; the repository stores them in the outbox in the same transaction. */
    private final List<PaymentCompleted> newEvents = new ArrayList<>();

    private PaymentStatus status;
    private FailureCode failureCode;
    private String txId;
    private Instant updatedAt;
    /** Optimistic-locking token owned by the repository: a stale copy can never overwrite a newer one. */
    private long version;

    private Payment(PaymentId id, ChargeRequest request, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.request = Objects.requireNonNull(request, "request");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.history = new ArrayList<>();
    }

    /** New payment in status CREATED. */
    public static Payment create(PaymentId id, ChargeRequest request, Instant now) {
        Payment payment = new Payment(id, request, now);
        payment.status = PaymentStatus.CREATED;
        payment.updatedAt = now;
        payment.history.add(new PaymentStatusChange(null, PaymentStatus.CREATED, "payment created", now));
        return payment;
    }

    /** Rebuilds a payment loaded from storage. No rules are re-applied: the data was valid when saved. */
    public static Payment restore(
            PaymentId id,
            ChargeRequest request,
            Instant createdAt,
            PaymentStatus status,
            FailureCode failureCode,
            String txId,
            Instant updatedAt,
            long version,
            List<PaymentStatusChange> history) {
        Payment payment = new Payment(id, request, createdAt);
        payment.status = Objects.requireNonNull(status, "status");
        payment.failureCode = failureCode;
        payment.txId = txId;
        payment.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        payment.version = version;
        payment.history.addAll(history);
        return payment;
    }

    /**
     * Moves to a status that needs no extra data (e.g. CLIENT_CHECKING, BALANCE_CHECKING, SUCCEEDED).
     * Failure statuses must use {@link #fail}, CONFIRMING must use {@link #markTransferSent}.
     */
    public void moveTo(PaymentStatus target, String reason, Instant at) {
        if (FailureCode.isFailureStatus(target)) {
            throw new IllegalPaymentTransitionException("Use fail(FailureCode, ...) to move to " + target);
        }
        if (target == PaymentStatus.CONFIRMING) {
            throw new IllegalPaymentTransitionException("Use markTransferSent(txId, ...) to move to CONFIRMING");
        }
        apply(target, reason, at, null);
    }

    /** The wallet accepted the transfer; we now wait for blockchain confirmations. */
    public void markTransferSent(String transactionId, Instant at) {
        if (transactionId == null || transactionId.isBlank()) {
            throw new IllegalPaymentTransitionException("Transaction id is required to move to CONFIRMING");
        }
        apply(PaymentStatus.CONFIRMING, "transfer sent, tx " + transactionId, at, null);
        this.txId = transactionId;
    }

    /** Ends the payment without success; the code decides the final status. */
    public void fail(FailureCode code, String detail, Instant at) {
        Objects.requireNonNull(code, "code");
        String reason = detail == null || detail.isBlank() ? code.name() : code.name() + ": " + detail;
        apply(code.resultingStatus(), reason, at, code);
    }

    private void apply(PaymentStatus target, String reason, Instant at, FailureCode code) {
        Objects.requireNonNull(at, "at");
        STATE_MACHINE.assertTransition(status, target);
        history.add(new PaymentStatusChange(status, target, Objects.requireNonNull(reason, "reason"), at));
        status = target;
        updatedAt = at;
        if (code != null) {
            failureCode = code;
        }
        if (isTerminal()) {
            newEvents.add(new PaymentCompleted(id, request.merchantId(), status, failureCode, at));
        }
    }

    /** Returns the events raised since the last call and forgets them (called by the repository on save). */
    public List<PaymentCompleted> pullNewEvents() {
        List<PaymentCompleted> events = List.copyOf(newEvents);
        newEvents.clear();
        return events;
    }

    public boolean isTerminal() {
        return STATE_MACHINE.isTerminal(status);
    }

    public boolean isSucceeded() {
        return status == PaymentStatus.SUCCEEDED;
    }

    public PaymentId id() {
        return id;
    }

    public ChargeRequest request() {
        return request;
    }

    public PaymentStatus status() {
        return status;
    }

    public Optional<FailureCode> failureCode() {
        return Optional.ofNullable(failureCode);
    }

    public Optional<String> txId() {
        return Optional.ofNullable(txId);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public List<PaymentStatusChange> history() {
        return List.copyOf(history);
    }

    public long version() {
        return version;
    }

    /** Called by the repository after a successful save. */
    public void assignVersion(long newVersion) {
        this.version = newVersion;
    }
}
