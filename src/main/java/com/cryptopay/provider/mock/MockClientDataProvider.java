package com.cryptopay.provider.mock;

import com.cryptopay.config.properties.ClientDataProperties;
import com.cryptopay.provider.ClientDataProvider;
import com.cryptopay.provider.model.ClientData;
import com.cryptopay.provider.model.ClientData.ClientStatus;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * In-process stand-in for the client-data service, used by automated tests:
 * every client is ACTIVE except the ones in client-data.blocked-clients.
 */
@Component
@Qualifier(ClientDataProvider.ADAPTER)
@ConditionalOnProperty(name = "client-data.provider", havingValue = "mock")
@RequiredArgsConstructor
public class MockClientDataProvider implements ClientDataProvider {

    private final ClientDataProperties properties;

    @Override
    public Optional<ClientData> getClientData(String clientId) {
        ClientStatus status =
                properties.blockedClients().contains(clientId) ? ClientStatus.BLOCKED : ClientStatus.ACTIVE;
        return Optional.of(new ClientData(clientId, "Client " + clientId, status));
    }
}
