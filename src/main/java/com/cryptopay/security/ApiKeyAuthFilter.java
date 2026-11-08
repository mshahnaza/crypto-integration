package com.cryptopay.security;

import com.cryptopay.service.MerchantService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates calling services by the {@code X-API-Key} header for everything under /api/.
 * Only the SHA-256 hash of the key is stored and compared (see MerchantServiceImpl).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";

    private final MerchantService merchantService;
    private final ErrorResponseWriter errorWriter;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<AuthenticatedMerchant> merchant = merchantService.authenticate(request.getHeader(HEADER));
        if (merchant.isEmpty()) {
            errorWriter.write(
                    response,
                    HttpServletResponse.SC_UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Missing or invalid " + HEADER + " header");
            return;
        }
        request.setAttribute(AuthenticatedMerchant.ATTRIBUTE, merchant.get());
        chain.doFilter(request, response);
    }
}
