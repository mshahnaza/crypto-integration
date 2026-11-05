package com.cryptopay.payment.domain;

import com.cryptopay.client.domain.ClientId;
import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.shared.domain.DomainValidationException;
import com.cryptopay.shared.domain.Money;
import java.util.Locale;
import java.util.Objects;

/**
 * What a merchant asked for. Immutable; becomes part of the {@link Payment}.
 *
 * @param requestHash fingerprint of the original request, used to detect
 *                    "same Idempotency-Key, different body"
 * @param reference   free optional field (the "criteria" of the charge, e.g. order number), stored as is
 * @param callbackUrl optional http(s) URL that is notified when the payment is finished
 */
public record ChargeRequest(
        MerchantId merchantId,
        String idempotencyKey,
        String requestHash,
        ClientId clientId,
        Money amount,
        String reference,
        String callbackUrl) {

    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 255;
    public static final int MAX_REFERENCE_LENGTH = 255;
    public static final int MAX_CALLBACK_URL_LENGTH = 2048;

    public ChargeRequest {
        Objects.requireNonNull(merchantId, "merchantId");
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(requestHash, "requestHash");
        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new DomainValidationException(
                    "Idempotency key must be 1.." + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        if (!amount.isPositive()) {
            throw new DomainValidationException("Amount must be greater than zero");
        }
        if (reference != null && reference.length() > MAX_REFERENCE_LENGTH) {
            throw new DomainValidationException("reference must be at most " + MAX_REFERENCE_LENGTH + " characters");
        }
        if (callbackUrl != null && !isHttpUrl(callbackUrl)) {
            throw new DomainValidationException(
                    "callbackUrl must be an http(s) URL of at most " + MAX_CALLBACK_URL_LENGTH + " characters");
        }
    }

    private static boolean isHttpUrl(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        return url.length() <= MAX_CALLBACK_URL_LENGTH
                && (lower.startsWith("https://") || lower.startsWith("http://"))
                && url.chars().noneMatch(Character::isWhitespace);
    }
}
