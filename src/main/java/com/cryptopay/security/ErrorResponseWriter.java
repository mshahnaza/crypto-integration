package com.cryptopay.security;

import com.cryptopay.dto.common.BaseResponse;
import com.cryptopay.dto.common.ErrorDetails;
import com.cryptopay.interceptor.CorrelationIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/** Writes the standard BaseResponse error from a servlet filter (filters run before controller advice). */
@Component
@RequiredArgsConstructor
public class ErrorResponseWriter {

    private final ObjectMapper objectMapper;

    public void write(HttpServletResponse response, int status, String code, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        BaseResponse<ErrorDetails> body = BaseResponse.<ErrorDetails>builder()
                .success(false)
                .message(code)
                .result(new ErrorDetails(detail, MDC.get(CorrelationIdFilter.MDC_KEY)))
                .build();
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
