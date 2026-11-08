package com.cryptopay.dto.payment.filter;

import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.dto.common.BasePageRequest;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Schema(description = "Search payments of the calling merchant (newest first)")
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PaymentFilter extends BasePageRequest {

    @Schema(description = "Client id", example = "alice")
    private String clientId;

    @ArraySchema(schema = @Schema(description = "Statuses", example = "SUCCEEDED"))
    private List<PaymentStatus> statuses;

    @Schema(description = "Created from (UTC)", example = "2026-11-01T00:00:00Z")
    private Instant createdAtFrom;

    @Schema(description = "Created to (UTC)", example = "2026-12-31T23:59:59Z")
    private Instant createdAtTo;
}
