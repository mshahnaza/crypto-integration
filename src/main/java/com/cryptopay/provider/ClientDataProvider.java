package com.cryptopay.provider;

import com.cryptopay.provider.model.ClientData;
import java.util.Optional;

/**
 * External client-data service (the "ABC" service of the task): who the client is and whether they may pay.
 * Implementations: {@code HttpClientDataProvider} (the separate client-data-service) and
 * {@code MockClientDataProvider} (tests).
 *
 * <p>May throw {@link com.cryptopay.exception.ProviderUnavailableException} if the service does not answer.
 */
public interface ClientDataProvider {

    String ADAPTER = "clientDataAdapter";

    /** @return empty if the service does not know the client */
    Optional<ClientData> getClientData(String clientId);
}
