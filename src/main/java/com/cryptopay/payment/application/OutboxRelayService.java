package com.cryptopay.payment.application;

import com.cryptopay.payment.port.EventDeliveryException;
import com.cryptopay.payment.port.OutboxMessage;
import com.cryptopay.payment.port.OutboxRepository;
import com.cryptopay.payment.port.PaymentEventPublisher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Moves events from the outbox to the publisher (at-least-once delivery). Failed deliveries are retried
 * with growing pauses (10s, 20s, 40s ... max 1h) and given up after {@link #MAX_ATTEMPTS}.
 */
@Service
public class OutboxRelayService {

    static final int MAX_ATTEMPTS = 10;
    private static final Logger log = LoggerFactory.getLogger(OutboxRelayService.class);
    private static final int BATCH_SIZE = 50;
    private static final Duration LEASE = Duration.ofMinutes(1);
    private static final Duration FIRST_RETRY = Duration.ofSeconds(10);
    private static final Duration MAX_RETRY = Duration.ofHours(1);

    private final OutboxRepository outbox;
    private final PaymentEventPublisher publisher;
    private final Clock clock;

    public OutboxRelayService(OutboxRepository outbox, PaymentEventPublisher publisher, Clock clock) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.clock = clock;
    }

    /** @return number of events handled in this pass */
    public int relayDueEvents() {
        Instant now = clock.instant();
        List<OutboxMessage> due = outbox.claimDue(now, now.plus(LEASE), BATCH_SIZE);
        due.forEach(this::deliver);
        return due.size();
    }

    private void deliver(OutboxMessage message) {
        try {
            publisher.publish(message);
            outbox.markSent(message.id(), clock.instant());
        } catch (EventDeliveryException e) {
            int attempts = message.attempts() + 1;
            if (e.permanent() || attempts >= MAX_ATTEMPTS) {
                log.warn(
                        "Giving up event {} of payment {}: {}",
                        message.id(),
                        message.event().paymentId(),
                        e.getMessage());
                outbox.markGivenUp(message.id(), e.getMessage());
            } else {
                outbox.scheduleRetry(
                        message.id(), e.getMessage(), clock.instant().plus(backoff(attempts)));
            }
        }
    }

    static Duration backoff(int attempts) {
        Duration delay = FIRST_RETRY.multipliedBy(1L << Math.min(attempts - 1, 20));
        return delay.compareTo(MAX_RETRY) > 0 ? MAX_RETRY : delay;
    }
}
