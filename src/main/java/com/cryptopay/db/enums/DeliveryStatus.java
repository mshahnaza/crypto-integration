package com.cryptopay.db.enums;

/** Delivery state of an outbox event (merchant callback). */
public enum DeliveryStatus {
    PENDING,
    SENT,
    GIVEN_UP
}
