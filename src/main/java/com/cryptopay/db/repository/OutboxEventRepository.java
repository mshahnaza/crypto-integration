package com.cryptopay.db.repository;

import com.cryptopay.db.entity.OutboxEvent;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * Due events, locked for the current transaction. {@code SKIP LOCKED} ignores rows another app instance
     * is taking right now, so two instances never send the same event at the same time.
     */
    @Query(value = """
                    SELECT * FROM outbox_events
                    WHERE delivery_status = 'PENDING' AND next_attempt_at <= :now AND deleted = FALSE
                    ORDER BY next_attempt_at
                    LIMIT :limit
                    FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<OutboxEvent> lockDue(@Param("now") Instant now, @Param("limit") int limit);

    List<OutboxEvent> findByPaymentIdAndDeletedFalse(Long paymentId);
}
