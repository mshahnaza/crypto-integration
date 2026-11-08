package com.cryptopay.db.repository;

import com.cryptopay.db.entity.PaymentStatusHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentStatusHistoryRepository extends JpaRepository<PaymentStatusHistory, Long> {

    List<PaymentStatusHistory> findByPayment_IdAndDeletedFalseOrderByIdAsc(Long paymentId);
}
