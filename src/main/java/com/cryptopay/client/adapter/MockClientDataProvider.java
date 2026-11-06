package com.cryptopay.client.adapter;

import com.cryptopay.client.domain.ClientData;
import com.cryptopay.client.domain.ClientData.ClientStatus;
import com.cryptopay.client.domain.ClientId;
import com.cryptopay.client.port.ClientDataProvider;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** In-process stand-in for the client-data service, used by automated tests: every client is ACTIVE except client-data.blocked-clients. */
@Component
@Qualifier(ClientDataProviderConfig.CLIENT_DATA_ADAPTER)
@ConditionalOnProperty(name = "client-data.provider", havingValue = "mock")
class MockClientDataProvider implements ClientDataProvider {

    private final ClientDataProperties properties;

    MockClientDataProvider(ClientDataProperties properties) {
        this.properties = properties;
    }

    @Override
    public Optional<ClientData> getClientData(ClientId clientId) {
        ClientStatus status =
                properties.blockedClients().contains(clientId.value()) ? ClientStatus.BLOCKED : ClientStatus.ACTIVE;
        return Optional.of(new ClientData(clientId, "Client " + clientId.value(), status));
    }
}
