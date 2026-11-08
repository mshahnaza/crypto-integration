package com.cryptopay.exception;

import org.springframework.http.HttpStatus;

/** The resource does not exist or belongs to another merchant. HTTP 404. */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String code, String message) {
        super(code, HttpStatus.NOT_FOUND, message);
    }
}
