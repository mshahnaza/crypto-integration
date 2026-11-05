package com.cryptopay.wallet.adapter.mock;

import com.cryptopay.shared.domain.Currency;
import com.cryptopay.shared.domain.Money;
import com.cryptopay.wallet.adapter.resilience.WalletGatewayConfig;
import com.cryptopay.wallet.port.TransactionStatus;
import com.cryptopay.wallet.port.TransferRejectedException;
import com.cryptopay.wallet.port.TransferRequest;
import com.cryptopay.wallet.port.WalletGateway;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fake wallet network stored in PostgreSQL, for development and tests without a blockchain node.
 * Transfers are confirmed immediately. Overdraft is impossible even under parallel requests: the debit
 * is a single conditional UPDATE ("... WHERE balance >= amount"), which the database executes atomically.
 */
@Component
@Qualifier(WalletGatewayConfig.WALLET_ADAPTER)
@ConditionalOnProperty(name = "wallet.provider", havingValue = "mock", matchIfMissing = true)
public class MockWalletGateway implements WalletGateway {

    private final JdbcClient jdbc;
    private final MockWalletProperties properties;
    private final Clock clock;

    public MockWalletGateway(JdbcClient jdbc, MockWalletProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void createInitialWallets() {
        properties.initialBalances().forEach((walletRef, balance) -> createWalletIfMissing(walletRef, balance));
    }

    public void createWalletIfMissing(String walletRef, BigDecimal balance) {
        jdbc.sql("INSERT INTO mock_wallets (wallet_ref, currency, balance) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                .params(walletRef, properties.currency(), balance)
                .update();
    }

    @Override
    public boolean supports(Currency currency) {
        return properties.currency().equals(currency.code());
    }

    @Override
    public boolean walletExists(String walletRef) {
        return jdbc.sql("SELECT count(*) FROM mock_wallets WHERE wallet_ref = ?")
                        .param(walletRef)
                        .query(Long.class)
                        .single()
                > 0;
    }

    @Override
    public Money getBalance(String walletRef, Currency currency) {
        return jdbc.sql("SELECT balance FROM mock_wallets WHERE wallet_ref = ? AND currency = ?")
                .params(walletRef, currency.code())
                .query(BigDecimal.class)
                .optional()
                .map(balance -> new Money(balance, currency))
                .orElse(Money.zero(currency));
    }

    @Override
    @Transactional
    public String transfer(TransferRequest request) {
        BigDecimal amount = request.amount().amount();
        String currency = request.amount().currency().code();

        int debited = jdbc.sql("""
                        UPDATE mock_wallets SET balance = balance - ?
                        WHERE wallet_ref = ? AND currency = ? AND balance >= ?""")
                .params(amount, request.fromWallet(), currency, amount)
                .update();
        if (debited == 0) {
            throw new TransferRejectedException("insufficient funds in wallet " + request.fromWallet());
        }
        int credited = jdbc.sql("UPDATE mock_wallets SET balance = balance + ? WHERE wallet_ref = ? AND currency = ?")
                .params(amount, request.toWallet(), currency)
                .update();
        if (credited == 0) {
            // RuntimeException -> the debit above is rolled back
            throw new TransferRejectedException("destination wallet " + request.toWallet() + " not found");
        }

        String txId = "mock-" + UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO mock_transfers (tx_id, from_wallet, to_wallet, amount, currency, reference, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)""")
                .params(
                        txId,
                        request.fromWallet(),
                        request.toWallet(),
                        amount,
                        currency,
                        request.reference(),
                        Timestamp.from(clock.instant()))
                .update();
        return txId;
    }

    @Override
    public TransactionStatus getTransactionStatus(String walletRef, String txId) {
        boolean exists = jdbc.sql("SELECT count(*) FROM mock_transfers WHERE tx_id = ?")
                        .param(txId)
                        .query(Long.class)
                        .single()
                > 0;
        return exists ? TransactionStatus.confirmations(1) : TransactionStatus.droppedTransaction();
    }

    @Override
    public Optional<String> findTransferByReference(String walletRef, String reference) {
        return jdbc.sql("SELECT tx_id FROM mock_transfers WHERE from_wallet = ? AND reference = ?")
                .params(walletRef, reference)
                .query(String.class)
                .optional();
    }
}
