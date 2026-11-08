package com.cryptopay.dto.common;

import io.swagger.v3.oas.annotations.media.Schema;

/** {@code result} of a failed request. */
@Schema(description = "Error details")
public record ErrorDetails(
        @Schema(description = "What went wrong", example = "Header Idempotency-Key is required")
        String detail,

        @Schema(description = "Id of the request in the logs")
        String correlationId) {}
