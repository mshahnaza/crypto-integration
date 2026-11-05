package com.cryptopay.payment.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Pending events written together with payment changes (transactional outbox). */
public interface OutboxRepository {

    /**
     * Takes up to {@code limit} due events and hides them from other instances until {@code leaseUntil},
     * so two instances never deliver the same event at the same time.
     */
    List<OutboxMessage> claimDue(Instant now, Instant leaseUntil, int limit);

    void markSent(UUID id, Instant sentAt);

    void scheduleRetry(UUID id, String error, Instant nextAttemptAt);

    void markGivenUp(UUID id, String error);
}
