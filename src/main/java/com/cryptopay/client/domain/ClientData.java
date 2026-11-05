package com.cryptopay.client.domain;

import java.util.Objects;

/** Client data returned by the external client-data service ("ABC"). */
public record ClientData(ClientId id, String fullName, ClientStatus status) {

    public enum ClientStatus {
        ACTIVE,
        BLOCKED
    }

    public ClientData {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(status, "status");
    }

    public boolean isActive() {
        return status == ClientStatus.ACTIVE;
    }
}
