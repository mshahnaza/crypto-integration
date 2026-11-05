package com.cryptopay.payment.adapter.in.web;

import static com.cryptopay.shared.web.ErrorResponse.response;

import com.cryptopay.payment.application.DuplicateRequestException;
import com.cryptopay.payment.application.PaymentNotFoundException;
import com.cryptopay.shared.web.ErrorResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Payment-specific error codes; everything else falls through to the shared GlobalExceptionHandler. */
@RestControllerAdvice(assignableTypes = PaymentController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class PaymentExceptionHandler {

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ErrorResponse> missingHeader(MissingRequestHeaderException e) {
        if (PaymentController.IDEMPOTENCY_HEADER.equalsIgnoreCase(e.getHeaderName())) {
            return response(
                    HttpStatus.BAD_REQUEST,
                    "IDEMPOTENCY_KEY_REQUIRED",
                    "Header " + PaymentController.IDEMPOTENCY_HEADER + " is required");
        }
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Header " + e.getHeaderName() + " is required");
    }

    @ExceptionHandler(DuplicateRequestException.class)
    ResponseEntity<ErrorResponse> duplicate(DuplicateRequestException e) {
        return response(HttpStatus.CONFLICT, "DUPLICATE_REQUEST", e.getMessage());
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound(PaymentNotFoundException e) {
        return response(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", e.getMessage());
    }
}
