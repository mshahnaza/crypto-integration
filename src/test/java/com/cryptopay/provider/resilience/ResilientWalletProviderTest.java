package com.cryptopay.provider.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cryptopay.config.properties.ResilienceProperties;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.exception.ProviderUnavailableException;
import com.cryptopay.exception.TransferRejectedException;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.model.TransactionStatus;
import com.cryptopay.provider.model.TransferCommand;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ResilientWalletProviderTest {

    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final TransferCommand TRANSFER = new TransferCommand("a", "b", ONE, Currency.BTC, "ref");

    private final WalletProvider wallet = mock(WalletProvider.class);
    private final ResiliencePolicy policy = new ResiliencePolicy(
            "wallet", new ResilienceProperties(3, Duration.ofMillis(1), 50, 4, Duration.ofMinutes(1)));
    private final ResilientWalletProvider resilient = new ResilientWalletProvider(wallet, policy);

    @Test
    void readsAreRetriedAfterTemporaryFailure() {
        when(wallet.getBalance("a", Currency.BTC))
                .thenThrow(new ProviderUnavailableException("timeout"))
                .thenThrow(new ProviderUnavailableException("timeout"))
                .thenReturn(ONE);

        assertThat(resilient.getBalance("a", Currency.BTC)).isEqualTo(ONE);
        verify(wallet, times(3)).getBalance("a", Currency.BTC);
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
        when(wallet.supports(Currency.BTC)).thenReturn(true);
        when(wallet.findTransferByReference("a", "r")).thenReturn(java.util.Optional.of("tx"));
        when(wallet.getTransactionStatus("a", "tx")).thenReturn(TransactionStatus.confirmations(2));

        assertThat(resilient.supports(Currency.BTC)).isTrue();
        assertThat(resilient.findTransferByReference("a", "r")).contains("tx");
        assertThat(resilient.getTransactionStatus("a", "tx").confirmations()).isEqualTo(2);
    }
}
