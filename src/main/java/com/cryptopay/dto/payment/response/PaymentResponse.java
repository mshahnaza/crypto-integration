package com.cryptopay.dto.payment.response;

import com.cryptopay.db.enums.Currency;
import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "A payment")
@Data
@NoArgsConstructor
public class PaymentResponse {

    @Schema(description = "Payment id", example = "42")
    private Long id;

    @Schema(description = "Current status", example = "SUCCEEDED")
    private PaymentStatus status;

    @Schema(description = "Status in words", example = "Charged successfully")
    private String statusMessage;

    @Schema(description = "Why the payment failed (empty if it did not)", example = "INSUFFICIENT_FUNDS")
    private FailureCode failureCode;

    @Schema(description = "Client id", example = "alice")
    private String clientId;

    @Schema(description = "Amount, exact decimal as text", example = "0.01000000")
    private String amount;

    @Schema(description = "Currency", example = "BTC")
    private Currency currency;

    @Schema(description = "Reference given by the merchant", example = "order-1001")
    private String reference;

    @Schema(description = "Blockchain transaction id")
    private String txId;

    private Instant createdAt;

    private Instant updatedAt;

    @Schema(description = "All status changes in order (only for a single payment)")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<PaymentHistoryResponse> history;
}
