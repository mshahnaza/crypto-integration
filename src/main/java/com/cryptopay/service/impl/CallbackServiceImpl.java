package com.cryptopay.service.impl;

import com.cryptopay.db.entity.OutboxEvent;
import com.cryptopay.db.enums.DeliveryStatus;
import com.cryptopay.db.repository.OutboxEventRepository;
import com.cryptopay.exception.CallbackDeliveryException;
import com.cryptopay.provider.CallbackSender;
import com.cryptopay.provider.model.CallbackMessage;
import com.cryptopay.service.CallbackService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends events from the outbox to merchants (at-least-once delivery). Failed deliveries are retried with
 * growing pauses (10s, 20s, 40s ... max 1h) and given up after {@link #MAX_ATTEMPTS}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CallbackServiceImpl implements CallbackService {

    static final int MAX_ATTEMPTS = 10;
    private static final int BATCH_SIZE = 50;
    private static final Duration LEASE = Duration.ofMinutes(1);
    private static final Duration FIRST_RETRY = Duration.ofSeconds(10);
    private static final Duration MAX_RETRY = Duration.ofHours(1);

    private final OutboxEventRepository outboxRepository;
    private final CallbackSender callbackSender;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Override
    public int relayDueEvents() {
        List<OutboxEvent> due = claimDue(clock.instant());
        due.forEach(this::deliver);
        return due.size();
    }

    /**
     * Takes due events and pushes their next attempt into the future (a lease) in one short transaction,
     * so the HTTP call happens outside any DB transaction and no other instance takes the same events.
     */
    private List<OutboxEvent> claimDue(Instant now) {
        List<OutboxEvent> due = transactionTemplate.execute(status -> {
            List<OutboxEvent> events = outboxRepository.lockDue(now, BATCH_SIZE);
            events.forEach(e -> e.setNextAttemptAt(now.plus(LEASE)));
            return events;
        });
        return due == null ? List.of() : due;
    }

    private void deliver(OutboxEvent event) {
        int attempts = event.getAttempts() + 1;
        event.setAttempts(attempts);
        try {
            callbackSender.send(toMessage(event));
            event.setDeliveryStatus(DeliveryStatus.SENT);
            event.setSentAt(clock.instant());
        } catch (CallbackDeliveryException e) {
            event.setLastError(e.getMessage());
            if (e.isPermanent() || attempts >= MAX_ATTEMPTS) {
                log.warn("Giving up event {} of payment {}: {}", event.getId(), event.getPaymentId(), e.getMessage());
                event.setDeliveryStatus(DeliveryStatus.GIVEN_UP);
            } else {
                event.setNextAttemptAt(clock.instant().plus(backoff(attempts)));
            }
        }
        outboxRepository.save(event);
    }

    private static CallbackMessage toMessage(OutboxEvent event) {
        return new CallbackMessage(
                event.getId(),
                event.getPaymentId(),
                event.getPaymentStatus(),
                event.getFailureCode(),
                event.getOccurredAt(),
                event.getCallbackUrl());
    }

    static Duration backoff(int attempts) {
        Duration delay = FIRST_RETRY.multipliedBy(1L << Math.min(attempts - 1, 20));
        return delay.compareTo(MAX_RETRY) > 0 ? MAX_RETRY : delay;
    }
}
