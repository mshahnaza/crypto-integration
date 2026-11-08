package com.cryptopay.config.properties;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Mock wallet: currency and wallets created on start (wallet name -> balance). */
@ConfigurationProperties("wallet.mock")
public record MockWalletProperties(String currency, Map<String, BigDecimal> initialBalances) {

    public MockWalletProperties {
        currency = currency == null ? "BTC" : currency;
        initialBalances = initialBalances == null ? Map.of() : Map.copyOf(initialBalances);
    }
}
