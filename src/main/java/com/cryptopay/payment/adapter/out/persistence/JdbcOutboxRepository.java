package com.cryptopay.payment.adapter.out.persistence;

import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.FailureCode;
import com.cryptopay.payment.domain.PaymentCompleted;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.payment.port.OutboxMessage;
import com.cryptopay.payment.port.OutboxRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcOutboxRepository implements OutboxRepository {

    private final JdbcClient jdbc;

    JdbcOutboxRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * One atomic statement: pick due rows ({@code SKIP LOCKED} ignores rows another instance is taking right
     * now) and push their next attempt into the future, so the HTTP call happens outside any DB transaction.
     */
    @Override
    @Transactional
    public List<OutboxMessage> claimDue(Instant now, Instant leaseUntil, int limit) {
        return jdbc.sql("""
                        UPDATE outbox_events SET next_attempt_at = ?
                        WHERE id IN (SELECT id FROM outbox_events
                                     WHERE delivery_status = 'PENDING' AND next_attempt_at <= ?
                                     ORDER BY next_attempt_at LIMIT ? FOR UPDATE SKIP LOCKED)
                        RETURNING id, payment_id, merchant_id, payment_status, failure_code, callback_url,
                                  occurred_at, attempts""")
                .params(Timestamp.from(leaseUntil), Timestamp.from(now), limit)
                .query((rs, n) -> {
                    String failureCode = rs.getString("failure_code");
                    PaymentCompleted event = new PaymentCompleted(
                            new PaymentId(rs.getObject("payment_id", UUID.class)),
                            new MerchantId(rs.getObject("merchant_id", UUID.class)),
                            PaymentStatus.valueOf(rs.getString("payment_status")),
                            failureCode == null ? null : FailureCode.valueOf(failureCode),
                            rs.getTimestamp("occurred_at").toInstant());
                    return new OutboxMessage(
                            rs.getObject("id", UUID.class), event, rs.getString("callback_url"), rs.getInt("attempts"));
                })
                .list();
    }

    @Override
    public void markSent(UUID id, Instant sentAt) {
        jdbc.sql("UPDATE outbox_events SET delivery_status = 'SENT', sent_at = ?, attempts = attempts + 1 WHERE id = ?")
                .params(Timestamp.from(sentAt), id)
                .update();
    }

    @Override
    public void scheduleRetry(UUID id, String error, Instant nextAttemptAt) {
        jdbc.sql("""
                        UPDATE outbox_events SET attempts = attempts + 1, last_error = ?, next_attempt_at = ?
                        WHERE id = ?""").params(error, Timestamp.from(nextAttemptAt), id).update();
    }

    @Override
    public void markGivenUp(UUID id, String error) {
        jdbc.sql("""
                        UPDATE outbox_events SET delivery_status = 'GIVEN_UP', attempts = attempts + 1, last_error = ?
                        WHERE id = ?""").params(error, id).update();
    }
}
