package com.cryptopay.wallet.adapter.resilience;

import com.cryptopay.shared.domain.Currency;
import com.cryptopay.shared.domain.Money;
import com.cryptopay.shared.resilience.ResiliencePolicy;
import com.cryptopay.wallet.port.TransactionStatus;
import com.cryptopay.wallet.port.TransferRequest;
import com.cryptopay.wallet.port.WalletGateway;
import java.util.Optional;

/**
 * Decorator: adds retry and circuit breaker to ANY wallet implementation without changing it.
 * Reads are retried; {@link #transfer} is never retried, because a repeated transfer could charge twice.
 */
public class ResilientWalletGateway implements WalletGateway {

    private final WalletGateway delegate;
    private final ResiliencePolicy policy;

    public ResilientWalletGateway(WalletGateway delegate, ResiliencePolicy policy) {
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
    public Money getBalance(String walletRef, Currency currency) {
        return policy.callWithRetry(() -> delegate.getBalance(walletRef, currency));
    }

    @Override
    public String transfer(TransferRequest request) {
        return policy.callOnce(() -> delegate.transfer(request));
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
