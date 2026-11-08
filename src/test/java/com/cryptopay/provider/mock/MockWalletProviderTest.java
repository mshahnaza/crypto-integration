package com.cryptopay.provider.mock;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.WalletProviderContractTest;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.springframework.beans.factory.annotation.Autowired;

class MockWalletProviderTest extends AbstractIntegrationTest {

    @Autowired
    MockWalletProvider mockWallet;

    @Nested
    class Contract extends WalletProviderContractTest {

        @Override
        protected WalletProvider provider() {
            return mockWallet;
        }

        @Override
        protected String createWallet(BigDecimal balance) {
            String ref = "w-" + UUID.randomUUID();
            mockWallet.createWalletIfMissing(ref, balance);
            return ref;
        }

        @Override
        protected void confirmPendingTransactions() {
            // mock transfers are confirmed immediately
        }
    }
}
