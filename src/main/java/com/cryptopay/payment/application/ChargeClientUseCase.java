package com.cryptopay.payment.application;

import com.cryptopay.merchant.domain.Merchant;
import com.cryptopay.payment.domain.Payment;
import java.math.BigDecimal;

/** Inbound port: "charge my client X amount Y". Used by REST today, by a UI or a queue consumer later. */
public interface ChargeClientUseCase {

    ChargeResult charge(ChargeCommand command);

    record ChargeCommand(
            Merchant merchant,
            String idempotencyKey,
            String clientId,
            BigDecimal amount,
            String currency,
            String reference,
            String callbackUrl) {}

    /** @param replayed true if this is a repeated request and the stored result is returned */
    record ChargeResult(Payment payment, boolean replayed) {}
}
