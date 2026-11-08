package com.cryptopay.exception;

import org.springframework.http.HttpStatus;

/** Invalid input. HTTP 400. */
public class BadRequestException extends ApiException {

    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";

    public BadRequestException(String message) {
        this(VALIDATION_ERROR, message);
    }

    public BadRequestException(String code, String message) {
        super(code, HttpStatus.BAD_REQUEST, message);
    }
}
