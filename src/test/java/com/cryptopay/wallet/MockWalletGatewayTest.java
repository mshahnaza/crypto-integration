package com.cryptopay.wallet;

import com.cryptopay.AbstractIntegrationTest;
import com.cryptopay.wallet.adapter.mock.MockWalletGateway;
import com.cryptopay.wallet.port.WalletGateway;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.springframework.beans.factory.annotation.Autowired;

class MockWalletGatewayTest extends AbstractIntegrationTest {

    @Autowired
    MockWalletGateway mockWallet;

    @Nested
    class Contract extends WalletGatewayContractTest {

        @Override
        protected WalletGateway gateway() {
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
