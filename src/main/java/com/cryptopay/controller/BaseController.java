package com.cryptopay.controller;

import com.cryptopay.dto.common.BaseResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Shared helpers for REST controllers: every answer is wrapped in {@link BaseResponse}. */
public abstract class BaseController {

    protected <T> ResponseEntity<BaseResponse<T>> ok(T data) {
        return ResponseEntity.ok(BaseResponse.ok(data));
    }

    protected <T> BaseResponse<T> body(boolean success, String message, T data) {
        return BaseResponse.<T>builder()
                .success(success)
                .message(message)
                .result(data)
                .build();
    }

    protected static ResponseEntity.BodyBuilder status(HttpStatus status) {
        return ResponseEntity.status(status);
    }
}
