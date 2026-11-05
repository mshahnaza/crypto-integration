package com.cryptopay.merchant.domain;

import java.util.Objects;
import java.util.UUID;

public record MerchantId(UUID value) {

    public MerchantId {
        Objects.requireNonNull(value, "merchantId");
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
