package com.cryptopay.shared.domain;

/**
 * Base class for violations of business rules. Domain code never throws framework exceptions.
 */
public abstract class DomainException extends RuntimeException {

    protected DomainException(String message) {
        super(message);
    }
}
