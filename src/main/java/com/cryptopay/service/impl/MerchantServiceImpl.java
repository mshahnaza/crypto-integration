package com.cryptopay.service.impl;

import com.cryptopay.db.entity.Merchant;
import com.cryptopay.db.repository.MerchantRepository;
import com.cryptopay.security.AuthenticatedMerchant;
import com.cryptopay.service.MerchantService;
import com.cryptopay.util.Hashing;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * API keys are stored only as SHA-256 hashes and looked up by hash.
 *
 * <p>Why there is no separate constant-time comparison: the presented key is hashed first and the hash is
 * looked up by the database. Timing differences can at most reveal something about a SHA-256 hash, which
 * an attacker cannot steer, so they do not help to guess the key (same approach as GitHub/Stripe tokens).
 * API keys are random and long (see .env.example), so brute force is impractical and rate limited.
 */
@Service
@RequiredArgsConstructor
public class MerchantServiceImpl implements MerchantService {

    private final MerchantRepository merchantRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<AuthenticatedMerchant> authenticate(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return Optional.empty();
        }
        return merchantRepository
                .findByApiKeyHashAndActiveTrueAndDeletedFalse(Hashing.sha256Hex(apiKey))
                .map(m -> new AuthenticatedMerchant(m.getId(), m.getName(), m.getWalletRef()));
    }

    @Override
    public Merchant getReference(Long merchantId) {
        return merchantRepository.getReferenceById(merchantId);
    }
}
