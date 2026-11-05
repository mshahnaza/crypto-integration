package com.cryptopay.client.adapter;

import com.cryptopay.client.domain.ClientData;
import com.cryptopay.client.domain.ClientData.ClientStatus;
import com.cryptopay.client.domain.ClientId;
import com.cryptopay.client.port.ClientDataProvider;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Stand-in for the real "ABC" service: every client is ACTIVE except the ones listed in abc.blocked-clients. */
@Component
@Qualifier(ClientDataProviderConfig.CLIENT_DATA_ADAPTER)
@ConditionalOnProperty(name = "abc.provider", havingValue = "mock", matchIfMissing = true)
class MockClientDataProvider implements ClientDataProvider {

    private final AbcProperties properties;

    MockClientDataProvider(AbcProperties properties) {
        this.properties = properties;
    }

    @Override
    public Optional<ClientData> getClientData(ClientId clientId) {
        ClientStatus status =
                properties.blockedClients().contains(clientId.value()) ? ClientStatus.BLOCKED : ClientStatus.ACTIVE;
        return Optional.of(new ClientData(clientId, "Client " + clientId.value(), status));
    }
}
