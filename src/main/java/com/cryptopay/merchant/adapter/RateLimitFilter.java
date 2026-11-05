package com.cryptopay.merchant.adapter;

import com.cryptopay.merchant.domain.Merchant;
import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.shared.web.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Simple fixed-window limit per merchant API key (requests per minute), runs after {@link ApiKeyAuthFilter}.
 *
 * <p>Limitation, on purpose: counters live in memory of one instance. With N instances behind a load
 * balancer the effective limit is N x limit; a shared limit would need Redis or the reverse proxy.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    private final int requestsPerMinute;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Map<MerchantId, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(
            @Value("${rate-limit.requests-per-minute:120}") int requestsPerMinute,
            ObjectMapper objectMapper,
            Clock clock) {
        this.requestsPerMinute = requestsPerMinute;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !(request.getAttribute(ApiKeyAuthFilter.MERCHANT_ATTRIBUTE) instanceof Merchant);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Merchant merchant = (Merchant) request.getAttribute(ApiKeyAuthFilter.MERCHANT_ATTRIBUTE);
        long minute = clock.millis() / 60_000;
        Window window = windows.compute(
                merchant.id(), (id, w) -> w == null || w.minute() != minute ? new Window(minute, 1) : w.next());

        if (window.count() > requestsPerMinute) {
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(60 - (clock.millis() / 1000) % 60));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(
                    response.getOutputStream(),
                    ErrorResponse.of("RATE_LIMITED", "Too many requests, limit is " + requestsPerMinute + "/min"));
            return;
        }
        chain.doFilter(request, response);
    }

    private record Window(long minute, int count) {
        Window next() {
            return new Window(minute, count + 1);
        }
    }
}
