package com.cryptopay.shared.domain;

import java.util.Objects;

/**
 * A crypto currency with its number of decimal places (BTC = 8, ETH = 18, USDT = 6).
 * Instances come from {@link CurrencyRegistry}, so adding a currency does not change business code.
 */
public record Currency(String code, int scale) {

    public static final int MAX_SCALE = 18;

    public Currency {
        Objects.requireNonNull(code, "code");
        if (!code.matches("[A-Z0-9]{2,10}")) {
            throw new InvalidMoneyException("Invalid currency code: " + code);
        }
        if (scale < 0 || scale > MAX_SCALE) {
            throw new InvalidMoneyException("Currency scale must be 0.." + MAX_SCALE + ": " + scale);
        }
    }
}
