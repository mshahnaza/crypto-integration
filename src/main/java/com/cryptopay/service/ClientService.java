package com.cryptopay.service;

import com.cryptopay.db.entity.Client;
import com.cryptopay.dto.client.response.BalanceResponse;
import java.util.Optional;

/** Clients registered by merchants. */
public interface ClientService {

    Optional<Client> findClient(Long merchantId, String clientId);

    /**
     * Current wallet balance of a client.
     *
     * @throws com.cryptopay.exception.ResourceNotFoundException if the client is unknown or has no wallet
     */
    BalanceResponse getBalance(Long merchantId, String clientId, String currencyCode);
}
