package com.cryptopay.service;

import com.cryptopay.db.entity.Client;
import java.util.Optional;

/** Clients registered by merchants. */
public interface ClientService {

    Optional<Client> findClient(Long merchantId, String clientId);
}
