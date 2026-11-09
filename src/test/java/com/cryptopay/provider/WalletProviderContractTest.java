package com.cryptopay.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.db.enums.Currency;
import com.cryptopay.exception.TransferRejectedException;
import com.cryptopay.provider.model.TransferCommand;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * One set of rules every {@link WalletProvider} must follow. Each implementation (mock, Bitcoin Core) runs
 * these same tests, which proves they are interchangeable (Liskov substitution).
 */
public abstract class WalletProviderContractTest {

    protected abstract WalletProvider provider();

    /** Creates a wallet with the given balance and returns its reference. */
    protected abstract String createWallet(BigDecimal balance);

    /** Makes pending transactions confirmed (mine a block on a blockchain; nothing for the mock). */
    protected abstract void confirmPendingTransactions();

    private static TransferCommand transfer(String from, String to, String amount, String reference) {
        return new TransferCommand(from, to, new BigDecimal(amount), Currency.BTC, reference);
    }

    @Test
    void knowsWhichWalletsExist() {
        String wallet = createWallet(new BigDecimal("0.5"));

        assertThat(provider().walletExists(wallet)).isTrue();
        assertThat(provider()
                        .walletExists("missing-" + UUID.randomUUID().toString().substring(0, 8)))
                .isFalse();
        assertThat(provider().supports(Currency.BTC)).isTrue();
    }

    @Test
    void reportsBalance() {
        String wallet = createWallet(new BigDecimal("0.5"));

        assertThat(provider().getBalance(wallet, Currency.BTC)).isEqualByComparingTo("0.5");
    }

    @Test
    void transferMovesMoneyAndCanBeFoundByReference() {
        String from = createWallet(new BigDecimal("1"));
        String to = createWallet(BigDecimal.ZERO);
        String reference = UUID.randomUUID().toString();

        String txId = provider().transfer(transfer(from, to, "0.3", reference));
        confirmPendingTransactions();

        assertThat(txId).isNotBlank();
        assertThat(provider().getTransactionStatus(from, txId).confirmations()).isGreaterThanOrEqualTo(1);
        assertThat(provider().getTransactionStatus(from, txId).dropped()).isFalse();
        assertThat(provider().findTransferByReference(from, reference)).contains(txId);
        assertThat(provider().getBalance(to, Currency.BTC)).isEqualByComparingTo("0.3");
        // A blockchain also takes a network fee from the sender, so "at most".
        assertThat(provider().getBalance(from, Currency.BTC)).isLessThanOrEqualTo(new BigDecimal("0.7"));
    }

    @Test
    void refusesTransferWithoutEnoughMoney() {
        String from = createWallet(new BigDecimal("0.1"));
        String to = createWallet(BigDecimal.ZERO);

        assertThatThrownBy(() -> provider().transfer(transfer(from, to, "5", "ref")))
                .isInstanceOfSatisfying(
                        TransferRejectedException.class,
                        e -> assertThat(e.isNotEnoughFunds()).isTrue());
        assertThat(provider().getBalance(from, Currency.BTC)).isEqualByComparingTo("0.1");
    }

    @Test
    void unknownReferenceIsNotFound() {
        String wallet = createWallet(new BigDecimal("0.1"));

        assertThat(provider().findTransferByReference(wallet, "never-sent")).isEmpty();
    }
}
