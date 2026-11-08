package com.cryptopay.config;

import java.time.Clock;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class CoreConfig {

    /** Injected instead of calling Instant.now() directly, so time can be controlled in tests. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** created_at / updated_at of every entity come from the same clock. */
    @Bean
    public DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(clock.instant());
    }
}
