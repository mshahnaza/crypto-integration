package com.cryptopay.db.repository;

import com.cryptopay.db.entity.MockWallet;
import com.cryptopay.db.enums.Currency;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MockWalletRepository extends JpaRepository<MockWallet, Long> {

    boolean existsByWalletRefAndDeletedFalse(String walletRef);

    Optional<MockWallet> findByWalletRefAndCurrencyAndDeletedFalse(String walletRef, Currency currency);

    /** Creates the wallet only if it does not exist yet (safe when called in parallel). */
    @Modifying
    @Query(value = """
                    INSERT INTO mock_wallets (wallet_ref, currency, balance) VALUES (:walletRef, :currency, :balance)
                    ON CONFLICT (wallet_ref) DO NOTHING""", nativeQuery = true)
    int createIfMissing(
            @Param("walletRef") String walletRef,
            @Param("currency") String currency,
            @Param("balance") BigDecimal balance);

    /**
     * Takes money only if there is enough: one conditional UPDATE that the database runs atomically,
     * so parallel charges can never overdraw a wallet. @return 1 if debited, 0 if not enough money
     */
    @Modifying
    @Query("""
            UPDATE MockWallet w SET w.balance = w.balance - :amount
            WHERE w.walletRef = :walletRef AND w.currency = :currency AND w.balance >= :amount""")
    int debit(
            @Param("walletRef") String walletRef,
            @Param("currency") Currency currency,
            @Param("amount") BigDecimal amount);

    @Modifying
    @Query("""
            UPDATE MockWallet w SET w.balance = w.balance + :amount
            WHERE w.walletRef = :walletRef AND w.currency = :currency""")
    int credit(
            @Param("walletRef") String walletRef,
            @Param("currency") Currency currency,
            @Param("amount") BigDecimal amount);
}
