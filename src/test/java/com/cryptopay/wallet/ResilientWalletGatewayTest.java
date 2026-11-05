package com.cryptopay.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.shared.domain.Money;
import com.cryptopay.shared.port.ProviderUnavailableException;
import com.cryptopay.shared.resilience.ResiliencePolicy;
import com.cryptopay.shared.resilience.ResilienceProperties;
import com.cryptopay.wallet.adapter.resilience.ResilientWalletGateway;
import com.cryptopay.wallet.port.TransferRejectedException;
import com.cryptopay.wallet.port.TransferRequest;
import com.cryptopay.wallet.port.WalletGateway;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ResilientWalletGatewayTest {

    private static final Money ONE = Money.of("1", CurrencyRegistry.BTC);
    private static final TransferRequest TRANSFER = new TransferRequest("a", "b", ONE, "ref");

    private final WalletGateway wallet = mock(WalletGateway.class);
    private final ResiliencePolicy policy = new ResiliencePolicy(
            "wallet", new ResilienceProperties(3, Duration.ofMillis(1), 50, 4, Duration.ofMinutes(1)));
    private final ResilientWalletGateway resilient = new ResilientWalletGateway(wallet, policy);

    @Test
    void readsAreRetriedAfterTemporaryFailure() {
        when(wallet.getBalance("a", CurrencyRegistry.BTC))
                .thenThrow(new ProviderUnavailableException("timeout"))
                .thenThrow(new ProviderUnavailableException("timeout"))
                .thenReturn(ONE);

        assertThat(resilient.getBalance("a", CurrencyRegistry.BTC)).isEqualTo(ONE);
        verify(wallet, times(3)).getBalance("a", CurrencyRegistry.BTC);
    }

    @Test
    void transferIsNeverRetriedBecauseItCouldChargeTwice() {
        when(wallet.transfer(any())).thenThrow(new ProviderUnavailableException("read timeout"));

        assertThatThrownBy(() -> resilient.transfer(TRANSFER)).isInstanceOf(ProviderUnavailableException.class);
        verify(wallet, times(1)).transfer(any());
    }

    @Test
    void businessRejectionIsNotRetriedAndDoesNotOpenTheCircuit() {
        when(wallet.transfer(any())).thenThrow(new TransferRejectedException("insufficient funds"));

        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> resilient.transfer(TRANSFER)).isInstanceOf(TransferRejectedException.class);
        }
        verify(wallet, times(10)).transfer(any());
        assertThat(policy.state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void openCircuitFailsFastWithoutCallingTheWallet() {
        when(wallet.walletExists(anyString())).thenThrow(new ProviderUnavailableException("down"));
        for (int i = 0; i < 2; i++) { // 2 calls x 3 attempts = 6 recorded failures > window of 4
            assertThatThrownBy(() -> resilient.walletExists("a")).isInstanceOf(ProviderUnavailableException.class);
        }
        assertThat(policy.state()).isEqualTo(CircuitBreaker.State.OPEN);

        when(wallet.transfer(any())).thenReturn("tx");
        assertThatThrownBy(() -> resilient.transfer(TRANSFER))
                .isInstanceOf(ProviderUnavailableException.class)
                .hasMessage("wallet temporarily unavailable");
        verify(wallet, never()).transfer(any());
    }

    @Test
    void localChecksPassThrough() {
        when(wallet.supports(CurrencyRegistry.BTC)).thenReturn(true);
        when(wallet.findTransferByReference("a", "r")).thenReturn(java.util.Optional.of("tx"));
        when(wallet.getTransactionStatus("a", "tx"))
                .thenReturn(com.cryptopay.wallet.port.TransactionStatus.confirmations(2));

        assertThat(resilient.supports(CurrencyRegistry.BTC)).isTrue();
        assertThat(resilient.findTransferByReference("a", "r")).contains("tx");
        assertThat(resilient.getTransactionStatus("a", "tx").confirmations()).isEqualTo(2);
    }
}
