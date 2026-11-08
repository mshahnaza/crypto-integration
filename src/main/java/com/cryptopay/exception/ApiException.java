package com.cryptopay.exception;

import org.springframework.http.HttpStatus;

/**
 * An error returned to the API caller: a stable machine {@code code} (e.g. DUPLICATE_REQUEST), an HTTP
 * status and a human-readable message. GlobalExceptionHandler turns it into the BaseResponse envelope.
 */
public class ApiException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public ApiException(String code, HttpStatus status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
