package com.cryptopay.dto.common;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Base of every {@code *Filter} DTO: page (1-based) and size. */
@Data
@NoArgsConstructor
public class BasePageRequest {

    @Schema(description = "Page number (1-based)", example = "1")
    @Min(1)
    private Integer page = 1;

    @Schema(description = "Page size", example = "20")
    @Min(1)
    @Max(100)
    private Integer size = 20;

    public Pageable toPageable(Sort sort) {
        int p = page != null && page > 0 ? page - 1 : 0;
        int s = size != null && size > 0 ? Math.min(size, 100) : 20;
        return PageRequest.of(p, s, sort);
    }
}
