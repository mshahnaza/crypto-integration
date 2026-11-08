package com.cryptopay.config;

import com.cryptopay.config.properties.ResilienceProperties;
import com.cryptopay.provider.ClientDataProvider;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.resilience.ResiliencePolicy;
import com.cryptopay.provider.resilience.ResilientClientDataProvider;
import com.cryptopay.provider.resilience.ResilientWalletProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * External systems that services receive: the implementation chosen by configuration
 * ({@code wallet.provider}, {@code client-data.provider}) wrapped in the retry/circuit-breaker decorator.
 */
@Configuration
public class ProviderConfig {

    @Bean
    @Primary
    public WalletProvider walletProvider(
            @Qualifier(WalletProvider.ADAPTER) WalletProvider adapter, ResilienceProperties properties) {
        return new ResilientWalletProvider(adapter, new ResiliencePolicy("wallet", properties));
    }

    @Bean
    @Primary
    public ClientDataProvider clientDataProvider(
            @Qualifier(ClientDataProvider.ADAPTER) ClientDataProvider adapter, ResilienceProperties properties) {
        return new ResilientClientDataProvider(adapter, new ResiliencePolicy("client-data", properties));
    }
}
