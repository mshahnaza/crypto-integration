package com.cryptopay.client.domain;

import java.util.Objects;
import java.util.Optional;

/** A merchant's client known to our service, with the custodial wallet we manage for them (if any). */
public record RegisteredClient(ClientId id, String walletRef) {

    public RegisteredClient {
        Objects.requireNonNull(id, "id");
    }

    public Optional<String> wallet() {
        return walletRef == null || walletRef.isBlank() ? Optional.empty() : Optional.of(walletRef);
    }
}
