package com.cryptopay.provider.model;

import com.cryptopay.db.enums.Currency;
import java.math.BigDecimal;
import java.util.Objects;

/** @param reference our payment id, stored with the transfer so it can be found again */
public record TransferCommand(
        String fromWallet, String toWallet, BigDecimal amount, Currency currency, String reference) {

    public TransferCommand {
        Objects.requireNonNull(fromWallet, "fromWallet");
        Objects.requireNonNull(toWallet, "toWallet");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(reference, "reference");
    }
}
