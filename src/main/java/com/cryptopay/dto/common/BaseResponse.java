package com.cryptopay.dto.common;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Standard API envelope: every endpoint returns {@code BaseResponse<T>}.
 * <ul>
 *   <li>success: true - {@code result} holds the data, {@code message} is a human-readable text;</li>
 *   <li>success: false - {@code message} holds a stable machine code (e.g. INSUFFICIENT_FUNDS) and
 *       {@code result} the details.</li>
 * </ul>
 */
@Schema(description = "Standard API response")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BaseResponse<T> {

    @Schema(description = "true = request succeeded", example = "true")
    private boolean success;

    @Schema(description = "Human text on success, machine code on failure", example = "Charged successfully")
    private String message;

    @Schema(description = "Data on success, error details on failure")
    private T result;

    @Builder.Default
    @Schema(description = "Server time (UTC)")
    private Instant time = Instant.now();

    public static <T> BaseResponse<T> ok(T result) {
        return BaseResponse.<T>builder().success(true).result(result).build();
    }
}
