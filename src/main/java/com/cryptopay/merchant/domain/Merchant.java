package com.cryptopay.merchant.domain;

import java.util.Objects;

/** A service that is allowed to charge its clients through our API. */
public record Merchant(MerchantId id, String name, String walletRef) {

    public Merchant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(walletRef, "walletRef");
    }
}
