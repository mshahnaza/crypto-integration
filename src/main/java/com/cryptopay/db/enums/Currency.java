package com.cryptopay.db.enums;

import com.cryptopay.exception.BadRequestException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;

/** Supported currencies and their number of decimals. Money is always BigDecimal, never double. */
public enum Currency {
    BTC(8),
    ETH(18),
    USDT(6);

    private final int scale;

    Currency(int scale) {
        this.scale = scale;
    }

    public int getScale() {
        return scale;
    }

    public static Optional<Currency> find(String code) {
        return Arrays.stream(values()).filter(c -> c.name().equals(code)).findFirst();
    }

    /**
     * Brings an amount to the currency scale ({@code 1.5 BTC -> 1.50000000}). More decimals than the
     * currency allows is an error: money is never rounded silently.
     */
    public BigDecimal normalize(BigDecimal amount) {
        if (amount.stripTrailingZeros().scale() > scale) {
            throw new BadRequestException(
                    "Amount " + amount.toPlainString() + " has more than " + scale + " decimals allowed for " + name());
        }
        return amount.setScale(scale);
    }
}
