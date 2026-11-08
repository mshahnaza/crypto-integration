package com.cryptopay.service;

import com.cryptopay.db.entity.Merchant;
import com.cryptopay.security.AuthenticatedMerchant;
import java.util.Optional;

/** Merchants (services that call the API). */
public interface MerchantService {

    /** @return the active merchant with this API key, empty if the key is missing or unknown */
    Optional<AuthenticatedMerchant> authenticate(String apiKey);

    /** Reference for relations (no database query). */
    Merchant getReference(Long merchantId);
}
