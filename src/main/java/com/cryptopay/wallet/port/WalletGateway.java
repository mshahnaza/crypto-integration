package com.cryptopay.wallet.port;

import com.cryptopay.shared.domain.Currency;
import com.cryptopay.shared.domain.Money;
import java.util.Optional;

/**
 * Port to a crypto wallet network. Implementations: {@code MockWalletGateway} (fake network in our DB)
 * and {@code BitcoinRegtestWalletGateway} (real Bitcoin Core node over JSON-RPC). Which one is active is
 * chosen by {@code wallet.provider}; business code only sees this interface.
 *
 * <p>Every method may throw {@link com.cryptopay.shared.port.ProviderUnavailableException} when the
 * wallet does not answer (timeout, connection refused).
 */
public interface WalletGateway {

    boolean supports(Currency currency);

    boolean walletExists(String walletRef);

    Money getBalance(String walletRef, Currency currency);

    /**
     * Sends money. On success returns the transaction id.
     *
     * @throws TransferRejectedException if the wallet definitely refused (nothing was sent)
     */
    String transfer(TransferRequest request);

    TransactionStatus getTransactionStatus(String walletRef, String txId);

    /** Finds a transfer sent from {@code walletRef} with the given reference; used when the result was lost. */
    Optional<String> findTransferByReference(String walletRef, String reference);
}
