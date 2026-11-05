package com.cryptopay.shared.web;

import java.time.Instant;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** The one error format of the API. {@code code} is machine-readable, {@code message} is for humans. */
public record ErrorResponse(String code, String message, String correlationId, Instant timestamp) {

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, MDC.get(CorrelationIdFilter.MDC_KEY), Instant.now());
    }

    public static ResponseEntity<ErrorResponse> response(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(of(code, message));
    }
}
