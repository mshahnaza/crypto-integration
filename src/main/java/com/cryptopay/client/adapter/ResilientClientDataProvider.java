package com.cryptopay.client.adapter;

import com.cryptopay.client.domain.ClientData;
import com.cryptopay.client.domain.ClientId;
import com.cryptopay.client.port.ClientDataProvider;
import com.cryptopay.shared.resilience.ResiliencePolicy;
import java.util.Optional;

/** Decorator: retry + circuit breaker around the client-data ("ABC") adapter. Reading is safe to retry. */
class ResilientClientDataProvider implements ClientDataProvider {

    private final ClientDataProvider delegate;
    private final ResiliencePolicy policy;

    ResilientClientDataProvider(ClientDataProvider delegate, ResiliencePolicy policy) {
        this.delegate = delegate;
        this.policy = policy;
    }

    @Override
    public Optional<ClientData> getClientData(ClientId clientId) {
        return policy.callWithRetry(() -> delegate.getClientData(clientId));
    }
}
