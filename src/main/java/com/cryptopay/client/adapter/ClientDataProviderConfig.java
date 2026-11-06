package com.cryptopay.client.adapter;

import com.cryptopay.client.port.ClientDataProvider;
import com.cryptopay.shared.resilience.ResiliencePolicy;
import com.cryptopay.shared.resilience.ResilienceProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/** The client-data provider that use cases receive = the adapter chosen by {@code client-data.provider} + decorator. */
@Configuration
class ClientDataProviderConfig {

    static final String CLIENT_DATA_ADAPTER = "clientDataAdapter";

    @Bean
    @Primary
    ClientDataProvider clientDataProvider(
            @Qualifier(CLIENT_DATA_ADAPTER) ClientDataProvider adapter, ResilienceProperties properties) {
        return new ResilientClientDataProvider(adapter, new ResiliencePolicy("client-data", properties));
    }
}
