package com.cryptopay.wallet.adapter.mock;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("wallet.mock")
public record MockWalletProperties(String currency, Map<String, BigDecimal> initialBalances) {

    public MockWalletProperties {
        currency = currency == null ? "BTC" : currency;
        initialBalances = initialBalances == null ? Map.of() : Map.copyOf(initialBalances);
    }
}
