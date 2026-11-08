package com.cryptopay.exception;

import org.springframework.http.HttpStatus;

/** The same unique key was already used with different data. HTTP 409. */
public class DuplicateResourceException extends ApiException {

    public DuplicateResourceException(String code, String message) {
        super(code, HttpStatus.CONFLICT, message);
    }
}
