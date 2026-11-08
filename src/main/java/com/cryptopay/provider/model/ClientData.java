package com.cryptopay.provider.model;

/** What the client-data service tells about a client. */
public record ClientData(String id, String fullName, ClientStatus status) {

    public enum ClientStatus {
        ACTIVE,
        BLOCKED
    }

    public boolean isActive() {
        return status == ClientStatus.ACTIVE;
    }
}
