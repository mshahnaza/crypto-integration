package com.cryptopay.controller;

import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.dto.common.BaseResponse;
import com.cryptopay.dto.payment.filter.PaymentFilter;
import com.cryptopay.dto.payment.request.ChargeRequest;
import com.cryptopay.dto.payment.response.ChargeResult;
import com.cryptopay.dto.payment.response.PagePaymentResponse;
import com.cryptopay.dto.payment.response.PaymentResponse;
import com.cryptopay.security.AuthenticatedMerchant;
import com.cryptopay.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin REST controller: only translates HTTP to service calls and back. Payments are never updated or
 * deleted through the API (a charge is a fact), so there is no PUT and no DELETE.
 */
@RestController
@RequestMapping("${api.base-path}/payments")
@RequiredArgsConstructor
@Tag(name = "OPERATIONS: Payments", description = "Charge clients and read payments")
public class PaymentController extends BaseController {

    public static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final PaymentService service;

    // 1. GET BY ID
    @GetMapping("/{id}")
    @Operation(summary = "Get a payment with its full status history")
    public ResponseEntity<BaseResponse<PaymentResponse>> findById(
            @Parameter(hidden = true) @RequestAttribute(AuthenticatedMerchant.ATTRIBUTE) AuthenticatedMerchant merchant,
            @Parameter(description = "Payment id", example = "1") @PathVariable Long id) {
        return ok(service.get(id, merchant.id()));
    }

    // 2. FILTER
    @PostMapping("/filter")
    @Operation(summary = "Payments of the calling merchant, newest first, with paging")
    public ResponseEntity<BaseResponse<PagePaymentResponse>> findAllWithFilter(
            @Parameter(hidden = true) @RequestAttribute(AuthenticatedMerchant.ATTRIBUTE) AuthenticatedMerchant merchant,
            @Valid @RequestBody(required = false) PaymentFilter filter) {
        return ok(service.findAllWithFilter(merchant.id(), filter == null ? new PaymentFilter() : filter));
    }

    // 3. CREATE (charge)
    @PostMapping
    @Operation(
            summary = "Charge a client",
            description = "201 = charged successfully, 202 = sent and waiting for confirmation, "
                    + "422 = business rejection (message = failure code), 503 = provider unavailable. "
                    + "Repeating a request with the same Idempotency-Key returns the same payment "
                    + "and never charges twice.")
    public ResponseEntity<BaseResponse<PaymentResponse>> charge(
            @Parameter(hidden = true) @RequestAttribute(AuthenticatedMerchant.ATTRIBUTE) AuthenticatedMerchant merchant,
            @Parameter(description = "Unique key per charge, e.g. a UUID", example = "order-1001-attempt-1")
                    @RequestHeader(IDEMPOTENCY_HEADER)
                    String idempotencyKey,
            @Valid @RequestBody ChargeRequest request) {
        ChargeResult result = service.charge(merchant, idempotencyKey, request);
        PaymentResponse payment = result.payment();
        boolean failed = payment.getFailureCode() != null;
        String message = failed ? payment.getFailureCode().name() : payment.getStatusMessage();
        return status(httpStatus(payment))
                .header(REPLAYED_HEADER, String.valueOf(result.replayed()))
                .body(body(!failed, message, payment));
    }

    private static HttpStatus httpStatus(PaymentResponse payment) {
        if (payment.getFailureCode() == FailureCode.PROVIDER_UNAVAILABLE) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        if (payment.getFailureCode() != null) {
            return HttpStatus.UNPROCESSABLE_ENTITY;
        }
        return switch (payment.getStatus()) {
            case SUCCEEDED -> HttpStatus.CREATED;
            default -> HttpStatus.ACCEPTED; // still in progress (CONFIRMING / WITHDRAWING)
        };
    }
}
