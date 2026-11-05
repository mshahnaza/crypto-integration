package com.cryptopay.shared.domain;

import static com.cryptopay.shared.domain.CurrencyRegistry.BTC;
import static com.cryptopay.shared.domain.CurrencyRegistry.ETH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void normalisesToCurrencyScale() {
        assertThat(Money.of("1.5", BTC)).isEqualTo(Money.of("1.50000000", BTC));
        assertThat(Money.of("1.5", BTC).amount().scale()).isEqualTo(8);
        assertThat(Money.of("1.5", BTC)).hasToString("1.50000000 BTC");
    }

    @Test
    void rejectsMoreDecimalsThanCurrencyAllows() {
        assertThatThrownBy(() -> Money.of("0.000000001", BTC)).isInstanceOf(InvalidMoneyException.class);
        assertThat(Money.of("0.000000001", ETH).isPositive()).isTrue();
    }

    @Test
    void trailingZerosBeyondScaleAreFine() {
        assertThat(Money.of("2.0000000000", BTC)).isEqualTo(Money.of("2", BTC));
    }

    @Test
    void rejectsNegativeAndGarbage() {
        assertThatThrownBy(() -> Money.of("-1", BTC)).isInstanceOf(InvalidMoneyException.class);
        assertThatThrownBy(() -> Money.of("1e", BTC)).isInstanceOf(InvalidMoneyException.class);
    }

    @Test
    void arithmeticAndComparison() {
        Money one = Money.of("1", BTC);
        Money half = Money.of("0.5", BTC);

        assertThat(half.isLessThan(one)).isTrue();
        assertThat(one.isLessThan(one)).isFalse();
        assertThat(one.minus(half)).isEqualTo(half);
        assertThat(half.plus(half)).isEqualTo(one);
        assertThat(Money.zero(BTC).isPositive()).isFalse();
    }

    @Test
    void cannotGoBelowZero() {
        assertThatThrownBy(() -> Money.of("0.5", BTC).minus(Money.of("1", BTC)))
                .isInstanceOf(InvalidMoneyException.class);
    }

    @Test
    void currenciesNeverMix() {
        assertThatThrownBy(() -> Money.of("1", BTC).isLessThan(Money.of("1", ETH)))
                .isInstanceOf(InvalidMoneyException.class)
                .hasMessageContaining("Currency mismatch");
    }

    @Test
    void registryFindsKnownCurrenciesOnly() {
        CurrencyRegistry registry = CurrencyRegistry.defaults();

        assertThat(registry.get("BTC")).isEqualTo(BTC);
        assertThat(registry.find("DOGE")).isEmpty();
        assertThat(registry.find(null)).isEmpty();
        assertThatThrownBy(() -> registry.get("DOGE")).isInstanceOf(InvalidMoneyException.class);
    }
}
