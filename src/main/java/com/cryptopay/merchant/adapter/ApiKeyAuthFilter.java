package com.cryptopay.merchant.adapter;

import com.cryptopay.merchant.domain.Merchant;
import com.cryptopay.merchant.port.MerchantRepository;
import com.cryptopay.shared.Hashing;
import com.cryptopay.shared.web.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates calling services by the {@code X-API-Key} header for everything under /api/.
 * Only the SHA-256 hash of the key is stored and compared.
 *
 * <p>Why there is no separate constant-time comparison: the presented key is hashed first and the hash is
 * looked up by the database. Timing differences can at most reveal something about a SHA-256 hash, which
 * an attacker cannot steer, so they do not help to guess the key (same approach as GitHub/Stripe tokens).
 * API keys are random and long (see .env.example), so brute force is impractical and rate limited.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";
    public static final String MERCHANT_ATTRIBUTE = "authenticatedMerchant";

    private final MerchantRepository merchants;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthFilter(MerchantRepository merchants, ObjectMapper objectMapper) {
        this.merchants = merchants;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String apiKey = request.getHeader(HEADER);
        Optional<Merchant> merchant = apiKey == null || apiKey.isBlank()
                ? Optional.empty()
                : merchants.findActiveByApiKeyHash(Hashing.sha256Hex(apiKey));

        if (merchant.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(
                    response.getOutputStream(),
                    ErrorResponse.of("UNAUTHORIZED", "Missing or invalid " + HEADER + " header"));
            return;
        }
        request.setAttribute(MERCHANT_ATTRIBUTE, merchant.get());
        chain.doFilter(request, response);
    }
}
