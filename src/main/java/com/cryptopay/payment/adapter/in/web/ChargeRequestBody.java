package com.cryptopay.payment.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Schema(description = "Charge a client")
public record ChargeRequestBody(
        @Schema(example = "alice") @NotBlank @Size(max = 128) @Pattern(regexp = "[A-Za-z0-9_.:@-]+")
        String clientId,

        @Schema(example = "0.01", description = "Exact decimal, max 18 fraction digits")
        @NotNull
        @Positive
        @Digits(integer = 20, fraction = 18)
        BigDecimal amount,

        @Schema(example = "BTC") @NotBlank @Size(max = 10) String currency,

        @Schema(example = "order-1001", description = "Optional criteria/reference of the charge, stored as is")
        @Size(max = 255)
        String reference,

        @Schema(
                example = "https://merchant.example/payment-callback",
                description = "Optional. POSTed with the result when the payment is finished")
        @Size(max = 2048)
        @Pattern(regexp = "https?://\\S+")
        String callbackUrl) {}
