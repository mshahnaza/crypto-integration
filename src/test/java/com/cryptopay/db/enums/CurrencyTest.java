package com.cryptopay.db.enums;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.exception.BadRequestException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CurrencyTest {

    @Test
    void normalisesToCurrencyScale() {
        assertThat(Currency.BTC.normalize(new BigDecimal("1.5"))).isEqualTo(new BigDecimal("1.50000000"));
        assertThat(Currency.USDT.normalize(new BigDecimal("2"))).isEqualTo(new BigDecimal("2.000000"));
    }

    @Test
    void trailingZerosBeyondScaleAreFine() {
        assertThat(Currency.BTC.normalize(new BigDecimal("0.100000000000"))).isEqualTo(new BigDecimal("0.10000000"));
    }

    @Test
    void moreDecimalsThanAllowedIsAnErrorNotRounding() {
        assertThatThrownBy(() -> Currency.BTC.normalize(new BigDecimal("0.000000001")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("8 decimals");
    }

    @Test
    void findsKnownCurrenciesOnly() {
        assertThat(Currency.find("BTC")).contains(Currency.BTC);
        assertThat(Currency.find("DOGE")).isEmpty();
        assertThat(Currency.find(null)).isEmpty();
    }
}
