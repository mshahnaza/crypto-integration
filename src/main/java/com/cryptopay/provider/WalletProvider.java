package com.cryptopay.provider;

import com.cryptopay.db.enums.Currency;
import com.cryptopay.provider.model.TransactionStatus;
import com.cryptopay.provider.model.TransferCommand;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * A crypto wallet network. Implementations: {@code BitcoinWalletProvider} (real Bitcoin Core node over
 * JSON-RPC) and {@code MockWalletProvider} (fake network in our DB, for tests). Which one is active is
 * chosen by {@code wallet.provider}; services only see this interface.
 *
 * <p>Every method may throw {@link com.cryptopay.exception.ProviderUnavailableException} when the wallet
 * does not answer (timeout, connection refused).
 */
public interface WalletProvider {

    /** Qualifier of the concrete implementation; services get the resilient decorator around it. */
    String ADAPTER = "walletAdapter";

    boolean supports(Currency currency);

    boolean walletExists(String walletRef);

    BigDecimal getBalance(String walletRef, Currency currency);

    /**
     * Sends money. On success returns the transaction id.
     *
     * @throws com.cryptopay.exception.TransferRejectedException if the wallet definitely refused (nothing sent)
     */
    String transfer(TransferCommand command);

    TransactionStatus getTransactionStatus(String walletRef, String txId);

    /** Finds a transfer sent from {@code walletRef} with the given reference; used when the result was lost. */
    Optional<String> findTransferByReference(String walletRef, String reference);
}
