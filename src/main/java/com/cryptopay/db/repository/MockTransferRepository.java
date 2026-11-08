package com.cryptopay.db.repository;

import com.cryptopay.db.entity.MockTransfer;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MockTransferRepository extends JpaRepository<MockTransfer, Long> {

    boolean existsByTxIdAndDeletedFalse(String txId);

    Optional<MockTransfer> findFirstByFromWalletAndReferenceAndDeletedFalse(String fromWallet, String reference);
}
