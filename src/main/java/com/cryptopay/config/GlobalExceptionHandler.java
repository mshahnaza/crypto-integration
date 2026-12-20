package com.cryptopay.config;

import com.cryptopay.controller.PaymentController;
import com.cryptopay.dto.common.BaseResponse;
import com.cryptopay.dto.common.ErrorDetails;
import com.cryptopay.exception.ApiException;
import com.cryptopay.exception.BadRequestException;
import com.cryptopay.exception.ProviderUnavailableException;
import com.cryptopay.interceptor.CorrelationIdFilter;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Turns exceptions into the standard {@link BaseResponse} error:
 * {@code success=false}, {@code message} = stable machine code, {@code result} = details.
 * Internal details (hosts, stack traces) are only logged, never returned.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String VALIDATION_ERROR = BadRequestException.VALIDATION_ERROR;

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(ApiException e) {
        log.warn("API error [{}] {}: {}", e.getStatus().value(), e.getCode(), e.getMessage());
        return error(e.getStatus(), e.getCode(), e.getMessage());
    }

    /** Reading a balance has no payment to store the failure in, so the caller gets it directly. */
    @ExceptionHandler(ProviderUnavailableException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(ProviderUnavailableException e) {
        log.warn("Provider unavailable: {}", e.getMessage());
        return error(
                HttpStatus.SERVICE_UNAVAILABLE,
                "PROVIDER_UNAVAILABLE",
                "External service unavailable, try again later");
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(MissingRequestHeaderException e) {
        String code = PaymentController.IDEMPOTENCY_HEADER.equalsIgnoreCase(e.getHeaderName())
                ? "IDEMPOTENCY_KEY_REQUIRED"
                : VALIDATION_ERROR;
        return error(HttpStatus.BAD_REQUEST, code, "Header " + e.getHeaderName() + " is required");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(MethodArgumentNotValidException e) {
        String details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return error(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, "Malformed JSON body");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(MethodArgumentTypeMismatchException e) {
        return error(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, "Invalid value for " + e.getName());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(NoResourceFoundException e) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "No such endpoint");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(HttpRequestMethodNotSupportedException e) {
        return error(
                HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Method " + e.getMethod() + " is not supported");
    }

    /** Last resort: log everything, tell the caller nothing about internals. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<BaseResponse<ErrorDetails>> handle(Exception e) {
        log.error("Unexpected error", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected error");
    }

    private static ResponseEntity<BaseResponse<ErrorDetails>> error(HttpStatus status, String code, String detail) {
        return ResponseEntity.status(status)
                .body(BaseResponse.<ErrorDetails>builder()
                        .success(false)
                        .message(code)
                        .result(new ErrorDetails(detail, MDC.get(CorrelationIdFilter.MDC_KEY)))
                        .build());
    }
}
