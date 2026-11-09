package com.cryptopay.service.impl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cryptopay.db.entity.OutboxEvent;
import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.entity.PaymentStatusHistory;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.db.repository.OutboxEventRepository;
import com.cryptopay.db.repository.PaymentRepository;
import com.cryptopay.db.repository.PaymentStatusHistoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Repositories backed by maps instead of PostgreSQL, so service logic can be tested without a database.
 * Like the real auditing, every save sets updatedAt from the clock.
 */
final class InMemoryPaymentStore {

    final PaymentRepository payments = mock(PaymentRepository.class);
    final PaymentStatusHistoryRepository history = mock(PaymentStatusHistoryRepository.class);
    final OutboxEventRepository outbox = mock(OutboxEventRepository.class);

    private final Map<Long, Payment> byId = new LinkedHashMap<>();
    private final List<PaymentStatusHistory> historyRows = new ArrayList<>();
    private final List<OutboxEvent> events = new ArrayList<>();
    private final AtomicLong ids = new AtomicLong();
    private PaymentStatus lastSavedStatus;

    InMemoryPaymentStore(Clock clock) {
        when(payments.saveAndFlush(any())).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(ids.incrementAndGet());
                p.setCreatedAt(clock.instant());
            }
            p.setUpdatedAt(clock.instant());
            byId.put(p.getId(), p);
            lastSavedStatus = p.getStatus();
            return p;
        });
        when(payments.findByIdAndMerchant_IdAndDeletedFalse(anyLong(), anyLong()))
                .thenAnswer(inv -> Optional.ofNullable(byId.get((Long) inv.getArgument(0))));
        when(payments.findByMerchant_IdAndIdempotencyKeyAndDeletedFalse(anyLong(), anyString()))
                .thenAnswer(inv -> byId.values().stream()
                        .filter(p -> p.getIdempotencyKey().equals(inv.getArgument(1)))
                        .findFirst());
        when(payments.findByStatusAndUpdatedAtLessThanEqualAndDeletedFalse(any(), any(), any()))
                .thenAnswer(inv -> byId.values().stream()
                        .filter(p -> p.getStatus() == inv.getArgument(0)
                                && !p.getUpdatedAt().isAfter((Instant) inv.getArgument(1)))
                        .toList());
        when(payments.findByStatusInAndUpdatedAtLessThanEqualAndDeletedFalse(any(), any(), any()))
                .thenAnswer(inv -> byId.values().stream()
                        .filter(p -> ((java.util.Collection<?>) inv.getArgument(0)).contains(p.getStatus())
                                && !p.getUpdatedAt().isAfter((Instant) inv.getArgument(1)))
                        .toList());
        when(history.save(any())).thenAnswer(inv -> {
            historyRows.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        when(history.findByPayment_IdAndDeletedFalseOrderByIdAsc(anyLong()))
                .thenAnswer(inv -> historyRows.stream()
                        .filter(h -> h.getPayment().getId().equals(inv.getArgument(0)))
                        .toList());
        when(outbox.save(any())).thenAnswer(inv -> {
            events.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
    }

    Payment byId(Long id) {
        return byId.get(id);
    }

    List<PaymentStatus> historyOf(Long paymentId) {
        return historyRows.stream()
                .filter(h -> h.getPayment().getId().equals(paymentId))
                .map(PaymentStatusHistory::getToStatus)
                .toList();
    }

    List<OutboxEvent> events() {
        return events;
    }

    PaymentStatus lastSavedStatus() {
        return lastSavedStatus;
    }
}
