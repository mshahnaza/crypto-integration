package com.cryptopay.provider.resilience;

import com.cryptopay.provider.ClientDataProvider;
import com.cryptopay.provider.model.ClientData;
import java.util.Optional;

/** Decorator: retry + circuit breaker around the client-data provider. Reading is safe to retry. */
public class ResilientClientDataProvider implements ClientDataProvider {

    private final ClientDataProvider delegate;
    private final ResiliencePolicy policy;

    public ResilientClientDataProvider(ClientDataProvider delegate, ResiliencePolicy policy) {
        this.delegate = delegate;
        this.policy = policy;
    }

    @Override
    public Optional<ClientData> getClientData(String clientId) {
        return policy.callWithRetry(() -> delegate.getClientData(clientId));
    }
}
