package com.cryptopay.wallet.port;

import com.cryptopay.shared.domain.Money;
import java.util.Objects;

/** @param reference our payment id, stored with the transfer so it can be found again */
public record TransferRequest(String fromWallet, String toWallet, Money amount, String reference) {

    public TransferRequest {
        Objects.requireNonNull(fromWallet, "fromWallet");
        Objects.requireNonNull(toWallet, "toWallet");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(reference, "reference");
    }
}
