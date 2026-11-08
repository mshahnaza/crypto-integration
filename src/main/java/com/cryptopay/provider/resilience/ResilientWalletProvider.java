package com.cryptopay.provider.resilience;

import com.cryptopay.db.enums.Currency;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.model.TransactionStatus;
import com.cryptopay.provider.model.TransferCommand;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Decorator: adds retry and circuit breaker to ANY wallet implementation without changing it.
 * Reads are retried; {@link #transfer} is never retried, because a repeated transfer could charge twice.
 */
public class ResilientWalletProvider implements WalletProvider {

    private final WalletProvider delegate;
    private final ResiliencePolicy policy;

    public ResilientWalletProvider(WalletProvider delegate, ResiliencePolicy policy) {
        this.delegate = delegate;
        this.policy = policy;
    }

    @Override
    public boolean supports(Currency currency) {
        return delegate.supports(currency); // local check, no network call
    }

    @Override
    public boolean walletExists(String walletRef) {
        return policy.callWithRetry(() -> delegate.walletExists(walletRef));
    }

    @Override
    public BigDecimal getBalance(String walletRef, Currency currency) {
        return policy.callWithRetry(() -> delegate.getBalance(walletRef, currency));
    }

    @Override
    public String transfer(TransferCommand command) {
        return policy.callOnce(() -> delegate.transfer(command));
    }

    @Override
    public TransactionStatus getTransactionStatus(String walletRef, String txId) {
        return policy.callWithRetry(() -> delegate.getTransactionStatus(walletRef, txId));
    }

    @Override
    public Optional<String> findTransferByReference(String walletRef, String reference) {
        return policy.callWithRetry(() -> delegate.findTransferByReference(walletRef, reference));
    }
}
