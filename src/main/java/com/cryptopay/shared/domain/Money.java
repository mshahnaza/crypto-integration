package com.cryptopay.shared.domain;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Non-negative amount in an explicit currency. Never uses floating point.
 * The amount is normalised to the currency scale, so {@code 1.5 BTC} equals {@code 1.50000000 BTC};
 * more decimals than the currency allows is an error (no silent rounding of money).
 */
public record Money(BigDecimal amount, Currency currency) {

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (amount.signum() < 0) {
            throw new InvalidMoneyException("Amount must not be negative: " + amount.toPlainString());
        }
        BigDecimal stripped = amount.stripTrailingZeros();
        if (stripped.scale() > currency.scale()) {
            throw new InvalidMoneyException("Amount " + amount.toPlainString() + " has more than " + currency.scale()
                    + " decimals allowed for " + currency.code());
        }
        amount = amount.setScale(currency.scale()); // exact, never rounds (checked above)
    }

    public static Money of(String amount, Currency currency) {
        try {
            return new Money(new BigDecimal(amount), currency);
        } catch (NumberFormatException e) {
            throw new InvalidMoneyException("Not a number: " + amount);
        }
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isLessThan(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) < 0;
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    /** @throws InvalidMoneyException if the result would be negative */
    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new InvalidMoneyException("Currency mismatch: " + currency.code() + " vs " + other.currency.code());
        }
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + currency.code();
    }
}
