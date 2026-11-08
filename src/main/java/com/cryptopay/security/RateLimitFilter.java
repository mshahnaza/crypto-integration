package com.cryptopay.security;

import com.cryptopay.config.properties.RateLimitProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Simple fixed-window limit per merchant (requests per minute), runs after {@link ApiKeyAuthFilter}.
 *
 * <p>Limitation, on purpose: counters live in memory of one instance. With N instances behind a load
 * balancer the effective limit is N x limit; a shared limit would need Redis or the reverse proxy.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final ErrorResponseWriter errorWriter;
    private final Clock clock;
    private final Map<Long, Window> windows = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !(request.getAttribute(AuthenticatedMerchant.ATTRIBUTE) instanceof AuthenticatedMerchant);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        AuthenticatedMerchant merchant = (AuthenticatedMerchant) request.getAttribute(AuthenticatedMerchant.ATTRIBUTE);
        long minute = clock.millis() / 60_000;
        Window window = windows.compute(
                merchant.id(), (id, w) -> w == null || w.minute() != minute ? new Window(minute, 1) : w.next());

        if (window.count() > properties.requestsPerMinute()) {
            response.setHeader("Retry-After", String.valueOf(60 - (clock.millis() / 1000) % 60));
            errorWriter.write(
                    response,
                    429,
                    "RATE_LIMITED",
                    "Too many requests, limit is " + properties.requestsPerMinute() + "/min");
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
