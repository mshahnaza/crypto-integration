package com.cryptopay.payment.adapter.in.web;

import com.cryptopay.merchant.adapter.ApiKeyAuthFilter;
import com.cryptopay.merchant.domain.Merchant;
import com.cryptopay.payment.application.ChargeClientUseCase;
import com.cryptopay.payment.application.ChargeClientUseCase.ChargeCommand;
import com.cryptopay.payment.application.ChargeClientUseCase.ChargeResult;
import com.cryptopay.payment.application.GetPaymentUseCase;
import com.cryptopay.payment.domain.FailureCode;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter. Only translates HTTP to use-case calls and back; a web UI or a mobile app later is just
 * another adapter on the same use cases.
 */
@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments")
public class PaymentController {

    public static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final ChargeClientUseCase chargeClient; // depends on use-case interfaces only (DIP)
    private final GetPaymentUseCase getPayment;

    public PaymentController(ChargeClientUseCase chargeClient, GetPaymentUseCase getPayment) {
        this.chargeClient = chargeClient;
        this.getPayment = getPayment;
    }

    @PostMapping
    @Operation(
            summary = "Charge a client",
            description =
                    "201 = charged successfully, 202 = sent and waiting for confirmation, "
                            + "422 = business rejection (see failureCode), 503 = provider unavailable. "
                            + "Repeating a request with the same Idempotency-Key returns the same payment and never charges twice.")
    public ResponseEntity<PaymentResponse> charge(
            @Parameter(hidden = true) @RequestAttribute(ApiKeyAuthFilter.MERCHANT_ATTRIBUTE) Merchant merchant,
            @Parameter(description = "Unique key per charge, e.g. a UUID", example = "order-1001-attempt-1")
                    @RequestHeader(IDEMPOTENCY_HEADER)
                    String idempotencyKey,
            @Valid @RequestBody ChargeRequestBody body) {

        ChargeResult result = chargeClient.charge(new ChargeCommand(
                merchant,
                idempotencyKey,
                body.clientId(),
                body.amount(),
                body.currency(),
                body.reference(),
                body.callbackUrl()));

        return ResponseEntity.status(httpStatus(result.payment()))
                .header(REPLAYED_HEADER, String.valueOf(result.replayed()))
                .body(PaymentResponse.of(result.payment()));
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "Get payment status and full status history")
    public PaymentResponse get(
            @Parameter(hidden = true) @RequestAttribute(ApiKeyAuthFilter.MERCHANT_ATTRIBUTE) Merchant merchant,
            @PathVariable UUID paymentId) {
        return PaymentResponse.of(getPayment.getPayment(new PaymentId(paymentId), merchant.id()));
    }

    @GetMapping
    @Operation(summary = "Latest payments of the calling merchant, newest first")
    public List<PaymentResponse> recent(
            @Parameter(hidden = true) @RequestAttribute(ApiKeyAuthFilter.MERCHANT_ATTRIBUTE) Merchant merchant,
            @Parameter(description = "1..100") @RequestParam(defaultValue = "20") int limit) {
        return getPayment.recentPayments(merchant.id(), limit).stream()
                .map(PaymentResponse::of)
                .toList();
    }

    private static HttpStatus httpStatus(Payment payment) {
        return switch (payment.status()) {
            case SUCCEEDED -> HttpStatus.CREATED;
            case CLIENT_NOT_FOUND, WALLET_NOT_FOUND, INSUFFICIENT_FUNDS -> HttpStatus.UNPROCESSABLE_ENTITY;
            case FAILED ->
                payment.failureCode()
                                .filter(c -> c == FailureCode.PROVIDER_UNAVAILABLE)
                                .isPresent()
                        ? HttpStatus.SERVICE_UNAVAILABLE
                        : HttpStatus.UNPROCESSABLE_ENTITY;
            default -> HttpStatus.ACCEPTED; // still in progress (CONFIRMING / WITHDRAWING)
        };
    }
}
