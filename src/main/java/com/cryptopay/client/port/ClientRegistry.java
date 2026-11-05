package com.cryptopay.client.port;

import com.cryptopay.client.domain.ClientId;
import com.cryptopay.client.domain.RegisteredClient;
import com.cryptopay.merchant.domain.MerchantId;
import java.util.Optional;

/** Our own list of clients per merchant and their wallets. */
public interface ClientRegistry {

    Optional<RegisteredClient> find(MerchantId merchantId, ClientId clientId);
}
