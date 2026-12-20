package com.cryptopay.dto.client.response;

import com.cryptopay.db.enums.Currency;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Wallet balance of a client")
public record BalanceResponse(
        @Schema(description = "Client id", example = "alice")
        String clientId,

        @Schema(description = "Balance, exact decimal as text", example = "1.50000000")
        String balance,

        @Schema(description = "Currency", example = "BTC") Currency currency) {}
