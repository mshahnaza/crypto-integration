package com.cryptopay.client.domain;

import com.cryptopay.shared.domain.DomainValidationException;

/** Client identifier as known by the merchant (an external id, unique per merchant). */
public record ClientId(String value) {

    public static final int MAX_LENGTH = 128;

    public ClientId {
        if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
            throw new DomainValidationException("clientId must be 1.." + MAX_LENGTH + " characters");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
