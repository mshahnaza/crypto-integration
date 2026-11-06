package com.cryptopay.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cryptopay.client.domain.ClientData;
import com.cryptopay.client.domain.ClientData.ClientStatus;
import com.cryptopay.client.domain.ClientId;
import com.cryptopay.client.domain.RegisteredClient;
import com.cryptopay.client.port.ClientDataProvider;
import com.cryptopay.client.port.ClientRegistry;
import com.cryptopay.merchant.domain.Merchant;
import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.application.ChargeClientUseCase.ChargeCommand;
import com.cryptopay.payment.domain.FailureCode;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.payment.port.PaymentRepository;
import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.shared.domain.Money;
import com.cryptopay.shared.port.ProviderUnavailableException;
import com.cryptopay.wallet.port.TransactionStatus;
import com.cryptopay.wallet.port.TransferRejectedException;
import com.cryptopay.wallet.port.WalletGateway;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The use case with all ports replaced by test doubles: shows that business logic does not depend on
 * the database, the wallet network or HTTP (Dependency Inversion), and covers failure paths that are
 * hard to produce with real systems (timeouts, lost answers).
 */
class ChargeClientServiceTest {

    private static final Merchant MERCHANT = new Merchant(new MerchantId(UUID.randomUUID()), "Shop", "merchant");
    private static final Money BALANCE = Money.of("1", CurrencyRegistry.BTC);

    private final InMemoryPayments payments = new InMemoryPayments();
    private final ClientRegistry clients = mock(ClientRegistry.class);
    private final ClientDataProvider clientData = mock(ClientDataProvider.class);
    private final WalletGateway wallet = mock(WalletGateway.class);
    private final MutableClock clock = new MutableClock();
    private ChargeClientService service;
    private PaymentConfirmationService confirmations;

    @BeforeEach
    void setUp() {
        confirmations = new PaymentConfirmationService(
                payments, clients, wallet, new PaymentProperties(1, Duration.ofMinutes(2)), clock);
        service = new ChargeClientService(
                payments, clients, clientData, wallet, confirmations, CurrencyRegistry.defaults(), clock);

        when(clients.find(any(), eq(new ClientId("alice"))))
                .thenReturn(Optional.of(new RegisteredClient(new ClientId("alice"), "alice-wallet")));
        when(clientData.getClientData(any()))
                .thenReturn(Optional.of(new ClientData(new ClientId("alice"), "Alice", ClientStatus.ACTIVE)));
        when(wallet.supports(CurrencyRegistry.BTC)).thenReturn(true);
        when(wallet.walletExists("alice-wallet")).thenReturn(true);
        when(wallet.getBalance(eq("alice-wallet"), any())).thenReturn(BALANCE);
    }

    @Test
    void clientDataTimeoutFailsSafelyWithoutTouchingTheWallet() {
        when(clientData.getClientData(any())).thenThrow(new ProviderUnavailableException("timeout"));

        Payment payment = charge("0.1");

        assertThat(payment.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.failureCode()).contains(FailureCode.PROVIDER_UNAVAILABLE);
        verify(wallet, never()).transfer(any());
    }

    @Test
    void walletRejectionEndsAsFailedWithNothingCharged() {
        when(wallet.transfer(any())).thenThrow(new TransferRejectedException("fee too high"));

        Payment payment = charge("0.1");

        assertThat(payment.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.failureCode()).contains(FailureCode.TRANSFER_REJECTED);
    }

    @Test
    void lostTransferAnswerIsNeverGuessedAndIsRecoveredLater() {
        when(wallet.transfer(any())).thenThrow(new ProviderUnavailableException("read timeout"));

        Payment payment = charge("0.1");
        assertThat(payment.status()).isEqualTo(PaymentStatus.WITHDRAWING); // unknown result: no guessing

        // Later the job finds the transfer in the wallet by our payment id and finishes the payment.
        when(wallet.findTransferByReference("alice-wallet", payment.id().toString()))
                .thenReturn(Optional.of("tx-9"));
        when(wallet.getTransactionStatus("alice-wallet", "tx-9")).thenReturn(TransactionStatus.confirmations(1));
        clock.advance(Duration.ofMinutes(3));
        confirmations.processPendingPayments();

        Payment recovered = payments.byId(payment.id());
        assertThat(recovered.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(recovered.txId()).contains("tx-9");
    }

    @Test
    void lostTransferThatNeverHappenedEndsAsFailed() {
        when(wallet.transfer(any())).thenThrow(new ProviderUnavailableException("read timeout"));
        Payment payment = charge("0.1");
        when(wallet.findTransferByReference(anyString(), anyString())).thenReturn(Optional.empty());

        clock.advance(Duration.ofMinutes(3));
        confirmations.processPendingPayments();

        assertThat(payments.byId(payment.id()).failureCode()).contains(FailureCode.TRANSFER_REJECTED);
    }

    @Test
    void blockchainPaymentWaitsForConfirmationsInBackground() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus("alice-wallet", "tx-1"))
                .thenReturn(TransactionStatus.confirmations(0), TransactionStatus.confirmations(1));

        Payment payment = charge("0.1");
        assertThat(payment.status()).isEqualTo(PaymentStatus.CONFIRMING);

        clock.advance(Duration.ofSeconds(10));
        confirmations.processPendingPayments();

        assertThat(payments.byId(payment.id()).status()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void droppedTransactionEndsAsFailed() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus("alice-wallet", "tx-1"))
                .thenReturn(TransactionStatus.confirmations(0), TransactionStatus.droppedTransaction());

        Payment payment = charge("0.1");
        confirmations.processPendingPayments();

        assertThat(payments.byId(payment.id()).failureCode()).contains(FailureCode.TRANSACTION_DROPPED);
    }

    @Test
    void everyStepIsSavedBeforeTheNextExternalCall() {
        when(wallet.transfer(any())).thenAnswer(inv -> {
            // At the moment of the transfer the payment is already stored as WITHDRAWING.
            assertThat(payments.lastSavedStatus()).isEqualTo(PaymentStatus.WITHDRAWING);
            return "tx-1";
        });
        when(wallet.getTransactionStatus(any(), any())).thenReturn(TransactionStatus.confirmations(1));

        assertThat(charge("0.1").status()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    private Payment charge(String amount) {
        return service.charge(new ChargeCommand(
                        MERCHANT, UUID.randomUUID().toString(), "alice", new BigDecimal(amount), "BTC", null, null))
                .payment();
    }

    /** Simple fake repository that keeps payments in a map. */
    static class InMemoryPayments implements PaymentRepository {
        private final Map<PaymentId, Payment> byId = new HashMap<>();
        private PaymentStatus lastSavedStatus;

        @Override
        public Optional<Payment> insertIfAbsent(Payment payment) {
            Optional<Payment> existing = byId.values().stream()
                    .filter(p ->
                            p.request().merchantId().equals(payment.request().merchantId())
                                    && p.request()
                                            .idempotencyKey()
                                            .equals(payment.request().idempotencyKey()))
                    .findFirst();
            if (existing.isEmpty()) {
                byId.put(payment.id(), payment);
                lastSavedStatus = payment.status();
            }
            return existing;
        }

        @Override
        public void update(Payment payment) {
            byId.put(payment.id(), payment);
            lastSavedStatus = payment.status();
        }

        @Override
        public Optional<Payment> findById(PaymentId id, MerchantId merchantId) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<Payment> findByStatusUpdatedBefore(PaymentStatus status, Instant before, int limit) {
            return new ArrayList<>(byId.values().stream()
                    .filter(p -> p.status() == status && !p.updatedAt().isAfter(before))
                    .toList());
        }

        @Override
        public List<Payment> findRecent(MerchantId merchantId, int limit) {
            return byId.values().stream().limit(limit).toList();
        }

        Payment byId(PaymentId id) {
            return byId.get(id);
        }

        PaymentStatus lastSavedStatus() {
            return lastSavedStatus;
        }
    }

    static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-11-05T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
