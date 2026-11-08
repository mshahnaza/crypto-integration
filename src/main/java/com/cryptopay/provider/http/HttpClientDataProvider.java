package com.cryptopay.provider.http;

import com.cryptopay.config.properties.ClientDataProperties;
import com.cryptopay.exception.ProviderUnavailableException;
import com.cryptopay.provider.ClientDataProvider;
import com.cryptopay.provider.model.ClientData;
import com.cryptopay.provider.model.ClientData.ClientStatus;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls the separate client-data service (the "ABC" service of the task, see client-data-service/):
 * {@code GET {client-data.base-url}/clients/{id}} with header {@code X-Service-Key}, returning
 * {@code {"id": "...", "fullName": "...", "status": "ACTIVE|BLOCKED"}}; 404 means unknown client.
 */
@Slf4j
@Component
@Qualifier(ClientDataProvider.ADAPTER)
@ConditionalOnProperty(name = "client-data.provider", havingValue = "http", matchIfMissing = true)
public class HttpClientDataProvider implements ClientDataProvider {

    private static final String UNAVAILABLE = "client-data service unavailable";

    private final RestClient restClient;

    public HttpClientDataProvider(ClientDataProperties properties, RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeout());
        factory.setReadTimeout(properties.timeout());
        this.restClient = builder.baseUrl(properties.baseUrl())
                .defaultHeader("X-Service-Key", properties.apiKey() == null ? "" : properties.apiKey())
                .requestFactory(factory)
                .build();
    }

    @Override
    public Optional<ClientData> getClientData(String clientId) {
        try {
            ClientDto dto = restClient.get().uri("/clients/{id}", clientId).exchange((request, response) -> {
                if (response.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                    return null;
                }
                if (!response.getStatusCode().is2xxSuccessful()) {
                    log.warn("Client-data service answered HTTP {} for a client lookup", response.getStatusCode());
                    throw new ProviderUnavailableException(UNAVAILABLE);
                }
                return response.bodyTo(ClientDto.class);
            });
            return Optional.ofNullable(dto)
                    .map(d -> new ClientData(clientId, d.fullName(), ClientStatus.valueOf(d.status())));
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("Client-data service call failed: {}", e.toString());
            throw new ProviderUnavailableException(UNAVAILABLE, e);
        }
    }

    record ClientDto(String id, String fullName, String status) {}
}
