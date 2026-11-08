package com.cryptopay.db.repository;

import com.cryptopay.db.entity.Merchant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MerchantRepository extends JpaRepository<Merchant, Long> {

    Optional<Merchant> findByIdAndDeletedFalse(Long id);

    Optional<Merchant> findByApiKeyHashAndActiveTrueAndDeletedFalse(String apiKeyHash);

    Optional<Merchant> findByNameAndDeletedFalse(String name);
}
