package com.cryptopay.merchant.adapter;

import com.cryptopay.merchant.domain.Merchant;
import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.merchant.port.MerchantRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcMerchantRepository implements MerchantRepository {

    private final JdbcClient jdbc;

    JdbcMerchantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Merchant> findActiveByApiKeyHash(String apiKeyHash) {
        return jdbc.sql("SELECT id, name, wallet_ref FROM merchants WHERE api_key_hash = ? AND active")
                .param(apiKeyHash)
                .query((rs, n) -> new Merchant(
                        new MerchantId(rs.getObject("id", UUID.class)),
                        rs.getString("name"),
                        rs.getString("wallet_ref")))
                .optional();
    }
}
