package com.cryptopay.config;

import com.cryptopay.db.entity.Client;
import com.cryptopay.db.entity.Merchant;
import com.cryptopay.db.repository.ClientRepository;
import com.cryptopay.db.repository.MerchantRepository;
import com.cryptopay.util.Hashing;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates a demo merchant and clients so the service can be shown right after start:
 * <ul>
 *   <li>alice - has a wallet with money (success)</li>
 *   <li>bob   - has a wallet with almost no money (INSUFFICIENT_FUNDS)</li>
 *   <li>carol - has no wallet (WALLET_NOT_FOUND)</li>
 *   <li>dave  - has a wallet but is BLOCKED in the client-data service (CLIENT_REJECTED)</li>
 * </ul>
 * Wallet names are the same in the mock wallet and in the Bitcoin regtest node.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "demo.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_MERCHANT = "Demo Shop";

    private final MerchantRepository merchantRepository;
    private final ClientRepository clientRepository;
    private final String apiKey;

    public DemoDataSeeder(
            MerchantRepository merchantRepository,
            ClientRepository clientRepository,
            @Value("${demo.api-key}") String apiKey) {
        this.merchantRepository = merchantRepository;
        this.clientRepository = clientRepository;
        this.apiKey = apiKey;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Merchant merchant = merchantRepository
                .findByNameAndDeletedFalse(DEMO_MERCHANT)
                .orElseGet(() -> Merchant.builder()
                        .name(DEMO_MERCHANT)
                        .walletRef("merchant")
                        .build());
        merchant.setApiKeyHash(Hashing.sha256Hex(apiKey));
        Merchant saved = merchantRepository.save(merchant);

        client(saved, "alice", "alice");
        client(saved, "bob", "bob");
        client(saved, "carol", null);
        client(saved, "dave", "dave");
        log.info("Demo merchant {} and clients alice, bob, carol, dave are ready", DEMO_MERCHANT);
    }

    private void client(Merchant merchant, String clientId, String walletRef) {
        if (!clientRepository.existsByMerchant_IdAndExternalIdAndDeletedFalse(merchant.getId(), clientId)) {
            clientRepository.save(Client.builder()
                    .merchant(merchant)
                    .externalId(clientId)
                    .walletRef(walletRef)
                    .build());
        }
    }
}
