package com.cryptopay.shared.config;

import com.cryptopay.shared.domain.CurrencyRegistry;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CoreConfig {

    /** Injected instead of calling Instant.now() directly, so time can be controlled in tests. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public CurrencyRegistry currencyRegistry() {
        return CurrencyRegistry.defaults();
    }
}
