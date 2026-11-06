package com.cryptopay.client.port;

import com.cryptopay.client.domain.ClientData;
import com.cryptopay.client.domain.ClientId;
import java.util.Optional;

/**
 * External client-data service (the "ABC" service of the task): who the client is and whether they may pay.
 *
 * @throws com.cryptopay.shared.port.ProviderUnavailableException if the service does not answer
 */
public interface ClientDataProvider {

    /** @return empty if the service does not know the client */
    Optional<ClientData> getClientData(ClientId clientId);
}
