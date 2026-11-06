package com.clientdata;

/** What this service knows about a client. */
public record ClientProfile(String id, String fullName, String email, Status status) {

    public enum Status {
        ACTIVE,
        BLOCKED
    }
}
