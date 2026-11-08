package com.cryptopay.service;

/** Delivers "payment finished" events from the outbox to merchants (at least once, with retries). */
public interface CallbackService {

    /** @return number of events handled in this pass */
    int relayDueEvents();
}
