package com.cryptopay.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.shared.domain.Money;
import com.cryptopay.wallet.port.TransferRejectedException;
import com.cryptopay.wallet.port.TransferRequest;
import com.cryptopay.wallet.port.WalletGateway;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * One set of rules every {@link WalletGateway} must follow. Each implementation (mock, Bitcoin Core) runs
 * these same tests, which proves they are interchangeable (Liskov substitution).
 */
public abstract class WalletGatewayContractTest {

    protected abstract WalletGateway gateway();

    /** Creates a wallet with the given balance and returns its reference. */
    protected abstract String createWallet(BigDecimal balance);

    /** Makes pending transactions confirmed (mine a block on a blockchain; nothing for the mock). */
    protected abstract void confirmPendingTransactions();

    private static Money btc(String amount) {
        return Money.of(amount, CurrencyRegistry.BTC);
    }

    @Test
    void knowsWhichWalletsExist() {
        String wallet = createWallet(new BigDecimal("0.5"));

        assertThat(gateway().walletExists(wallet)).isTrue();
        assertThat(gateway()
                        .walletExists("missing-" + UUID.randomUUID().toString().substring(0, 8)))
                .isFalse();
        assertThat(gateway().supports(CurrencyRegistry.BTC)).isTrue();
    }

    @Test
    void reportsBalance() {
        String wallet = createWallet(new BigDecimal("0.5"));

        assertThat(gateway().getBalance(wallet, CurrencyRegistry.BTC)).isEqualTo(btc("0.5"));
    }

    @Test
    void transferMovesMoneyAndCanBeFoundByReference() {
        String from = createWallet(new BigDecimal("1"));
        String to = createWallet(BigDecimal.ZERO);
        String reference = UUID.randomUUID().toString();

        String txId = gateway().transfer(new TransferRequest(from, to, btc("0.3"), reference));
        confirmPendingTransactions();

        assertThat(txId).isNotBlank();
        assertThat(gateway().getTransactionStatus(from, txId).confirmations()).isGreaterThanOrEqualTo(1);
        assertThat(gateway().getTransactionStatus(from, txId).dropped()).isFalse();
        assertThat(gateway().findTransferByReference(from, reference)).contains(txId);
        assertThat(gateway().getBalance(to, CurrencyRegistry.BTC)).isEqualTo(btc("0.3"));
        // A blockchain also takes a network fee from the sender, so "at most".
        assertThat(gateway().getBalance(from, CurrencyRegistry.BTC).isLessThan(btc("0.70000001")))
                .isTrue();
    }

    @Test
    void refusesTransferWithoutEnoughMoney() {
        String from = createWallet(new BigDecimal("0.1"));
        String to = createWallet(BigDecimal.ZERO);

        assertThatThrownBy(() -> gateway().transfer(new TransferRequest(from, to, btc("5"), "ref")))
                .isInstanceOf(TransferRejectedException.class);
        assertThat(gateway().getBalance(from, CurrencyRegistry.BTC)).isEqualTo(btc("0.1"));
    }

    @Test
    void unknownReferenceIsNotFound() {
        String wallet = createWallet(new BigDecimal("0.1"));

        assertThat(gateway().findTransferByReference(wallet, "never-sent")).isEmpty();
    }
}
