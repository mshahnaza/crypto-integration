package com.cryptopay.provider.mock;

import com.cryptopay.config.properties.MockWalletProperties;
import com.cryptopay.db.entity.MockTransfer;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.db.repository.MockTransferRepository;
import com.cryptopay.db.repository.MockWalletRepository;
import com.cryptopay.exception.TransferRejectedException;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.model.TransactionStatus;
import com.cryptopay.provider.model.TransferCommand;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fake wallet network stored in PostgreSQL, for development and tests without a blockchain node.
 * Transfers are confirmed immediately. Overdraft is impossible even under parallel requests: the debit
 * is a single conditional UPDATE ("... WHERE balance >= amount"), which the database runs atomically.
 */
@Component
@Qualifier(WalletProvider.ADAPTER)
@ConditionalOnProperty(name = "wallet.provider", havingValue = "mock", matchIfMissing = true)
@RequiredArgsConstructor
public class MockWalletProvider implements WalletProvider {

    private final MockWalletRepository walletRepository;
    private final MockTransferRepository transferRepository;
    private final MockWalletProperties properties;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void createInitialWallets() {
        properties.initialBalances().forEach(this::createWalletIfMissing);
    }

    @Transactional
    public void createWalletIfMissing(String walletRef, BigDecimal balance) {
        walletRepository.createIfMissing(walletRef, properties.currency(), balance);
    }

    @Override
    public boolean supports(Currency currency) {
        return currency.name().equals(properties.currency());
    }

    @Override
    public boolean walletExists(String walletRef) {
        return walletRepository.existsByWalletRefAndDeletedFalse(walletRef);
    }

    @Override
    public BigDecimal getBalance(String walletRef, Currency currency) {
        return walletRepository
                .findByWalletRefAndCurrencyAndDeletedFalse(walletRef, currency)
                .map(w -> currency.normalize(w.getBalance()))
                .orElse(BigDecimal.ZERO.setScale(currency.getScale()));
    }

    @Override
    @Transactional
    public String transfer(TransferCommand command) {
        if (walletRepository.debit(command.fromWallet(), command.currency(), command.amount()) == 0) {
            throw new TransferRejectedException("insufficient funds in wallet " + command.fromWallet(), true);
        }
        if (walletRepository.credit(command.toWallet(), command.currency(), command.amount()) == 0) {
            // RuntimeException -> the debit above is rolled back
            throw new TransferRejectedException("destination wallet " + command.toWallet() + " not found");
        }
        String txId = "mock-" + UUID.randomUUID();
        transferRepository.save(MockTransfer.builder()
                .txId(txId)
                .fromWallet(command.fromWallet())
                .toWallet(command.toWallet())
                .amount(command.amount())
                .currency(command.currency())
                .reference(command.reference())
                .build());
        return txId;
    }

    @Override
    public TransactionStatus getTransactionStatus(String walletRef, String txId) {
        return transferRepository.existsByTxIdAndDeletedFalse(txId)
                ? TransactionStatus.confirmations(1)
                : TransactionStatus.droppedTransaction();
    }

    @Override
    public Optional<String> findTransferByReference(String walletRef, String reference) {
        return transferRepository
                .findFirstByFromWalletAndReferenceAndDeletedFalse(walletRef, reference)
                .map(MockTransfer::getTxId);
    }
}
