package com.cryptopay.db.repository;

import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.enums.PaymentStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    /** A merchant sees only its own payments. */
    Optional<Payment> findByIdAndMerchant_IdAndDeletedFalse(Long id, Long merchantId);

    Optional<Payment> findByMerchant_IdAndIdempotencyKeyAndDeletedFalse(Long merchantId, String idempotencyKey);

    /** Used by the background job: payments in a status for longer than until {@code before}. */
    List<Payment> findByStatusAndUpdatedAtLessThanEqualAndDeletedFalse(
            PaymentStatus status, Instant before, Pageable pageable);

    /** Same for several statuses at once (payments interrupted before the transfer). */
    List<Payment> findByStatusInAndUpdatedAtLessThanEqualAndDeletedFalse(
            Collection<PaymentStatus> statuses, Instant before, Pageable pageable);
}
