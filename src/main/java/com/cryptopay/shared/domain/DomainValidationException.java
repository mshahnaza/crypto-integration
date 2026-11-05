package com.cryptopay.shared.domain;

/** Input that can never form a valid domain object (blank id, too long reference, ...). */
public class DomainValidationException extends DomainException {

    public DomainValidationException(String message) {
        super(message);
    }
}
