package com.cryptopay.dto.common;

import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Base of every {@code Page*Response} DTO: one page of a list. */
@Data
@NoArgsConstructor
public class BasePageResponse<T> {

    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private List<T> content;
}
