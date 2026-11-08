package com.cryptopay.dto.payment.response;

import com.cryptopay.db.enums.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "One status change of a payment")
@Data
@NoArgsConstructor
public class PaymentHistoryResponse {

    @Schema(description = "Previous status (empty for the first row)", example = "BALANCE_CHECKING")
    private PaymentStatus fromStatus;

    @Schema(description = "New status", example = "WITHDRAWING")
    private PaymentStatus toStatus;

    @Schema(description = "Why the status changed", example = "balance 1.50000000 BTC is enough, sending transfer")
    private String reason;

    @Schema(description = "When (UTC)")
    private Instant changedAt;
}
