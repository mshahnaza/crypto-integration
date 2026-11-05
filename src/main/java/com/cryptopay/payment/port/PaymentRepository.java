package com.cryptopay.payment.port;

import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.domain.PaymentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository {

    /**
     * Saves a new payment unless this merchant already used the same idempotency key.
     *
     * @return empty if saved; otherwise the payment that already owns the key
     */
    Optional<Payment> insertIfAbsent(Payment payment);

    /**
     * Saves status changes of an existing payment, its new history rows and its new events (outbox),
     * all in one transaction.
     *
     * @throws ConcurrentPaymentUpdateException if someone else changed it meanwhile
     */
    void update(Payment payment);

    Optional<Payment> findById(PaymentId id, MerchantId merchantId);

    List<Payment> findByStatusUpdatedBefore(PaymentStatus status, Instant before, int limit);

    /** Latest payments of one merchant, newest first. */
    List<Payment> findRecent(MerchantId merchantId, int limit);
}
