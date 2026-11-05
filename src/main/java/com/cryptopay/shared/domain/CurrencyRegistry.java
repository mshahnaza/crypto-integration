package com.cryptopay.shared.domain;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Supported currencies. Multi-currency support = one more entry here (later loaded from config).
 */
public final class CurrencyRegistry {

    public static final Currency BTC = new Currency("BTC", 8);
    public static final Currency ETH = new Currency("ETH", 18);
    public static final Currency USDT = new Currency("USDT", 6);

    private final Map<String, Currency> byCode;

    public CurrencyRegistry(Collection<Currency> currencies) {
        this.byCode = currencies.stream()
                .collect(Collectors.toUnmodifiableMap(Currency::code, Function.identity()));
    }

    public static CurrencyRegistry defaults() {
        return new CurrencyRegistry(java.util.List.of(BTC, ETH, USDT));
    }

    public Optional<Currency> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(byCode.get(code));
    }

    public Currency get(String code) {
        return find(code).orElseThrow(() -> new InvalidMoneyException("Unsupported currency: " + code));
    }
}
