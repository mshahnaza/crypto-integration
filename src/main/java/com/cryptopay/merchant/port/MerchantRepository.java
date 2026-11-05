package com.cryptopay.merchant.port;

import com.cryptopay.merchant.domain.Merchant;
import java.util.Optional;

public interface MerchantRepository {

    Optional<Merchant> findActiveByApiKeyHash(String apiKeyHash);
}
