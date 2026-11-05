package com.cryptopay.payment.adapter.out.persistence;

import com.cryptopay.client.domain.ClientId;
import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.ChargeRequest;
import com.cryptopay.payment.domain.FailureCode;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentCompleted;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.payment.domain.PaymentStatusChange;
import com.cryptopay.payment.port.ConcurrentPaymentUpdateException;
import com.cryptopay.payment.port.PaymentRepository;
import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.shared.domain.Money;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores payments with plain SQL. Two database features carry the important guarantees:
 * <ul>
 *   <li>{@code ON CONFLICT (merchant_id, idempotency_key) DO NOTHING} - a repeated request never creates
 *       a second payment, even if both arrive at the same moment on different app instances;</li>
 *   <li>{@code WHERE version = ?} - optimistic locking, an outdated copy cannot overwrite newer data.</li>
 * </ul>
 */
@Repository
class JdbcPaymentRepository implements PaymentRepository {

    private static final String SELECT_PAYMENT = """
            SELECT id, merchant_id, idempotency_key, request_hash, client_id, amount, currency, reference,
                   callback_url, status, failure_code, tx_id, created_at, updated_at, version
            FROM payments
            """;

    private final JdbcClient jdbc;
    private final CurrencyRegistry currencies;

    JdbcPaymentRepository(JdbcClient jdbc, CurrencyRegistry currencies) {
        this.jdbc = jdbc;
        this.currencies = currencies;
    }

    @Override
    @Transactional
    public Optional<Payment> insertIfAbsent(Payment payment) {
        ChargeRequest r = payment.request();
        int inserted = jdbc.sql("""
                        INSERT INTO payments (id, merchant_id, idempotency_key, request_hash, client_id, amount,
                                              currency, reference, callback_url, status, failure_code, tx_id,
                                              created_at, updated_at, version)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                        ON CONFLICT (merchant_id, idempotency_key) DO NOTHING""")
                .params(
                        payment.id().value(),
                        r.merchantId().value(),
                        r.idempotencyKey(),
                        r.requestHash(),
                        r.clientId().value(),
                        r.amount().amount(),
                        r.amount().currency().code(),
                        r.reference(),
                        r.callbackUrl(),
                        payment.status().name(),
                        failureCode(payment),
                        payment.txId().orElse(null),
                        ts(payment.createdAt()),
                        ts(payment.updatedAt()))
                .update();
        if (inserted == 0) {
            return Optional.of(findByIdempotencyKey(r.merchantId(), r.idempotencyKey())
                    .orElseThrow(() -> new IllegalStateException("Idempotency conflict but no payment found")));
        }
        insertHistory(payment.id(), payment.history());
        insertEvents(payment);
        payment.assignVersion(0);
        return Optional.empty();
    }

    @Override
    @Transactional
    public void update(Payment payment) {
        int updated = jdbc.sql("""
                        UPDATE payments
                        SET status = ?, failure_code = ?, tx_id = ?, updated_at = ?, version = version + 1
                        WHERE id = ? AND version = ?""")
                .params(
                        payment.status().name(),
                        failureCode(payment),
                        payment.txId().orElse(null),
                        ts(payment.updatedAt()),
                        payment.id().value(),
                        payment.version())
                .update();
        if (updated == 0) {
            throw new ConcurrentPaymentUpdateException("Payment " + payment.id() + " was changed concurrently");
        }
        int alreadySaved = jdbc.sql("SELECT count(*) FROM payment_status_history WHERE payment_id = ?")
                .param(payment.id().value())
                .query(Integer.class)
                .single();
        List<PaymentStatusChange> history = payment.history();
        insertHistory(payment.id(), history.subList(alreadySaved, history.size()));
        insertEvents(payment); // same transaction as the status change: the event cannot be lost
        payment.assignVersion(payment.version() + 1);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Payment> findRecent(MerchantId merchantId, int limit) {
        return jdbc.sql(SELECT_PAYMENT + " WHERE merchant_id = ? ORDER BY created_at DESC LIMIT ?")
                .params(merchantId.value(), limit)
                .query(this::mapPayment)
                .list();
    }

    @Override
    @Transactional(readOnly = true) // one connection for the payment and its history
    public Optional<Payment> findById(PaymentId id, MerchantId merchantId) {
        return jdbc.sql(SELECT_PAYMENT + " WHERE id = ? AND merchant_id = ?")
                .params(id.value(), merchantId.value())
                .query(this::mapPayment)
                .optional();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Payment> findByStatusUpdatedBefore(PaymentStatus status, Instant before, int limit) {
        return jdbc.sql(SELECT_PAYMENT + " WHERE status = ? AND updated_at <= ? ORDER BY updated_at LIMIT ?")
                .params(status.name(), ts(before), limit)
                .query(this::mapPayment)
                .list();
    }

    private Optional<Payment> findByIdempotencyKey(MerchantId merchantId, String key) {
        return jdbc.sql(SELECT_PAYMENT + " WHERE merchant_id = ? AND idempotency_key = ?")
                .params(merchantId.value(), key)
                .query(this::mapPayment)
                .optional();
    }

    private void insertEvents(Payment payment) {
        for (PaymentCompleted event : payment.pullNewEvents()) {
            jdbc.sql("""
                            INSERT INTO outbox_events (id, payment_id, merchant_id, event_type, payment_status,
                                                       failure_code, callback_url, occurred_at, next_attempt_at)
                            VALUES (?, ?, ?, 'PaymentCompleted', ?, ?, ?, ?, ?)""")
                    .params(
                            UUID.randomUUID(),
                            event.paymentId().value(),
                            event.merchantId().value(),
                            event.status().name(),
                            event.failureCode() == null
                                    ? null
                                    : event.failureCode().name(),
                            payment.request().callbackUrl(),
                            ts(event.occurredAt()),
                            ts(event.occurredAt()))
                    .update();
        }
    }

    private void insertHistory(PaymentId id, List<PaymentStatusChange> changes) {
        for (PaymentStatusChange change : changes) {
            jdbc.sql("""
                            INSERT INTO payment_status_history (payment_id, from_status, to_status, reason, changed_at)
                            VALUES (?, ?, ?, ?, ?)""")
                    .params(
                            id.value(),
                            change.from() == null ? null : change.from().name(),
                            change.to().name(),
                            change.reason(),
                            ts(change.at()))
                    .update();
        }
    }

    private Payment mapPayment(ResultSet rs, int rowNum) throws SQLException {
        PaymentId id = new PaymentId(rs.getObject("id", UUID.class));
        ChargeRequest request = new ChargeRequest(
                new MerchantId(rs.getObject("merchant_id", UUID.class)),
                rs.getString("idempotency_key"),
                rs.getString("request_hash"),
                new ClientId(rs.getString("client_id")),
                new Money(rs.getBigDecimal("amount"), currencies.get(rs.getString("currency"))),
                rs.getString("reference"),
                rs.getString("callback_url"));
        String failureCode = rs.getString("failure_code");
        return Payment.restore(
                id,
                request,
                rs.getTimestamp("created_at").toInstant(),
                PaymentStatus.valueOf(rs.getString("status")),
                failureCode == null ? null : FailureCode.valueOf(failureCode),
                rs.getString("tx_id"),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"),
                loadHistory(id));
    }

    private List<PaymentStatusChange> loadHistory(PaymentId id) {
        return jdbc.sql("""
                        SELECT from_status, to_status, reason, changed_at
                        FROM payment_status_history WHERE payment_id = ? ORDER BY id""")
                .param(id.value())
                .query((rs, n) -> {
                    String from = rs.getString("from_status");
                    return new PaymentStatusChange(
                            from == null ? null : PaymentStatus.valueOf(from),
                            PaymentStatus.valueOf(rs.getString("to_status")),
                            rs.getString("reason"),
                            rs.getTimestamp("changed_at").toInstant());
                })
                .list();
    }

    private static String failureCode(Payment payment) {
        return payment.failureCode().map(Enum::name).orElse(null);
    }

    private static Timestamp ts(Instant instant) {
        return Timestamp.from(instant);
    }
}
