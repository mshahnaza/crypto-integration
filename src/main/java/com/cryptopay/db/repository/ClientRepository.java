package com.cryptopay.db.repository;

import com.cryptopay.db.entity.Client;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ClientRepository extends JpaRepository<Client, Long> {

    Optional<Client> findByMerchant_IdAndExternalIdAndDeletedFalse(Long merchantId, String externalId);

    boolean existsByMerchant_IdAndExternalIdAndDeletedFalse(Long merchantId, String externalId);
}
