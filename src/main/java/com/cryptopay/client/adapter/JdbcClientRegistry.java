package com.cryptopay.client.adapter;

import com.cryptopay.client.domain.ClientId;
import com.cryptopay.client.domain.RegisteredClient;
import com.cryptopay.client.port.ClientRegistry;
import com.cryptopay.merchant.domain.MerchantId;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcClientRegistry implements ClientRegistry {

    private final JdbcClient jdbc;

    JdbcClientRegistry(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<RegisteredClient> find(MerchantId merchantId, ClientId clientId) {
        return jdbc.sql("SELECT external_id, wallet_ref FROM clients WHERE merchant_id = ? AND external_id = ?")
                .params(merchantId.value(), clientId.value())
                .query((rs, n) -> new RegisteredClient(new ClientId(rs.getString("external_id")),
                        rs.getString("wallet_ref")))
                .optional();
    }
}
