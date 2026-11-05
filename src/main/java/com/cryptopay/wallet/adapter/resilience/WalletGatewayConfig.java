package com.cryptopay.wallet.adapter.resilience;

import com.cryptopay.shared.resilience.ResiliencePolicy;
import com.cryptopay.shared.resilience.ResilienceProperties;
import com.cryptopay.wallet.port.WalletGateway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/** The wallet that use cases receive = the adapter chosen by {@code wallet.provider}, wrapped in the decorator. */
@Configuration
public class WalletGatewayConfig {

    /** Qualifier of the concrete wallet adapter. */
    public static final String WALLET_ADAPTER = "walletAdapter";

    @Bean
    @Primary
    public WalletGateway walletGateway(
            @Qualifier(WALLET_ADAPTER) WalletGateway adapter, ResilienceProperties properties) {
        return new ResilientWalletGateway(adapter, new ResiliencePolicy("wallet", properties));
    }
}
