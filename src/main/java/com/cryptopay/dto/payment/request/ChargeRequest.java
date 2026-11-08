package com.cryptopay.dto.payment.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "Charge a client")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChargeRequest {

    @Schema(
            description = "Client id in the merchant's system",
            example = "alice",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "clientId is required")
    @Size(max = 128, message = "clientId must be at most 128 characters")
    @Pattern(regexp = "[A-Za-z0-9_.:@-]+", message = "clientId contains invalid characters")
    private String clientId;

    @Schema(description = "Exact decimal amount", example = "0.01", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "amount is required")
    @Positive(message = "amount must be greater than zero")
    @Digits(integer = 20, fraction = 18, message = "amount has an invalid format")
    private BigDecimal amount;

    @Schema(description = "Currency code", example = "BTC", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "currency is required")
    @Size(max = 10, message = "currency must be at most 10 characters")
    private String currency;

    @Schema(
            description = "Optional criteria/reference of the charge (e.g. order number), stored as is",
            example = "order-1001")
    @Size(max = 255, message = "reference must be at most 255 characters")
    private String reference;

    @Schema(
            description = "Optional. Receives a POST with the result when the payment is finished",
            example = "https://merchant.example/payment-callback")
    @Size(max = 2048, message = "callbackUrl must be at most 2048 characters")
    @Pattern(regexp = "https?://\\S+", message = "callbackUrl must be an http(s) URL")
    private String callbackUrl;
}
