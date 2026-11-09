package com.cryptopay.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cryptopay.config.properties.PaymentProperties;
import com.cryptopay.db.entity.Client;
import com.cryptopay.db.entity.Merchant;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.dto.payment.request.ChargeRequest;
import com.cryptopay.dto.payment.response.ChargeResult;
import com.cryptopay.dto.payment.response.PaymentResponse;
import com.cryptopay.exception.BadRequestException;
import com.cryptopay.exception.DuplicateResourceException;
import com.cryptopay.exception.ProviderUnavailableException;
import com.cryptopay.exception.ResourceNotFoundException;
import com.cryptopay.exception.TransferRejectedException;
import com.cryptopay.mapper.PaymentMapperImpl;
import com.cryptopay.provider.ClientDataProvider;
import com.cryptopay.provider.WalletProvider;
import com.cryptopay.provider.model.ClientData;
import com.cryptopay.provider.model.ClientData.ClientStatus;
import com.cryptopay.provider.model.TransactionStatus;
import com.cryptopay.security.AuthenticatedMerchant;
import com.cryptopay.service.ClientService;
import com.cryptopay.service.MerchantService;
import com.cryptopay.service.PaymentStateMachine;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The charge scenario with the database, the wallet and the client-data service replaced by test doubles:
 * shows that business logic does not depend on them (Dependency Inversion) and covers failure paths that
 * are hard to produce with real systems (timeouts, lost answers).
 */
class PaymentServiceImplTest {

    private static final AuthenticatedMerchant MERCHANT = new AuthenticatedMerchant(1L, "Shop", "merchant");

    private final MutableClock clock = new MutableClock();
    private final InMemoryPaymentStore store = new InMemoryPaymentStore(clock);
    private final ClientService clientService = mock(ClientService.class);
    private final MerchantService merchantService = mock(MerchantService.class);
    private final ClientDataProvider clientData = mock(ClientDataProvider.class);
    private final WalletProvider wallet = mock(WalletProvider.class);
    private PaymentServiceImpl service;
    private PaymentConfirmationServiceImpl confirmations;

    @BeforeEach
    void setUp() {
        PaymentStatusServiceImpl statusService = new PaymentStatusServiceImpl(
                store.payments, store.history, store.outbox, new PaymentStateMachine(), clock);
        confirmations = new PaymentConfirmationServiceImpl(
                store.payments,
                statusService,
                clientService,
                wallet,
                new PaymentProperties(1, Duration.ofMinutes(2)),
                clock);
        service = new PaymentServiceImpl(
                store.payments,
                store.history,
                statusService,
                confirmations,
                clientService,
                merchantService,
                clientData,
                wallet,
                new PaymentMapperImpl());

        Merchant merchant =
                Merchant.builder().name("Shop").walletRef("merchant").build();
        merchant.setId(1L);
        when(merchantService.getReference(1L)).thenReturn(merchant);
        Client alice = Client.builder()
                .merchant(merchant)
                .externalId("alice")
                .walletRef("alice-wallet")
                .build();
        when(clientService.findClient(anyLong(), anyString())).thenReturn(Optional.empty());
        when(clientService.findClient(1L, "alice")).thenReturn(Optional.of(alice));
        when(clientData.getClientData(any()))
                .thenReturn(Optional.of(new ClientData("alice", "Alice", ClientStatus.ACTIVE)));
        when(wallet.supports(Currency.BTC)).thenReturn(true);
        when(wallet.walletExists("alice-wallet")).thenReturn(true);
        when(wallet.getBalance(eq("alice-wallet"), any())).thenReturn(new BigDecimal("1"));
    }

    @Test
    void happyPathRecordsEveryStepInOrderAndRaisesOneEvent() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus("alice-wallet", "tx-1")).thenReturn(TransactionStatus.confirmations(1));

        PaymentResponse payment = charge("0.1").payment();

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(payment.getStatusMessage()).isEqualTo("Charged successfully");
        assertThat(payment.getAmount()).isEqualTo("0.10000000");
        assertThat(store.historyOf(payment.getId()))
                .containsExactly(
                        PaymentStatus.CREATED,
                        PaymentStatus.CLIENT_CHECKING,
                        PaymentStatus.CLIENT_DATA_REQUESTED,
                        PaymentStatus.BALANCE_CHECKING,
                        PaymentStatus.WITHDRAWING,
                        PaymentStatus.CONFIRMING,
                        PaymentStatus.SUCCEEDED);
        assertThat(store.events()).singleElement().satisfies(e -> {
            assertThat(e.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
            assertThat(e.getPaymentId()).isEqualTo(payment.getId());
        });
    }

    @Test
    void everyStepIsSavedBeforeTheNextExternalCall() {
        when(wallet.transfer(any())).thenAnswer(inv -> {
            // At the moment of the transfer the payment is already stored as WITHDRAWING.
            assertThat(store.lastSavedStatus()).isEqualTo(PaymentStatus.WITHDRAWING);
            return "tx-1";
        });
        when(wallet.getTransactionStatus(any(), any())).thenReturn(TransactionStatus.confirmations(1));

        assertThat(charge("0.1").payment().getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void unknownClientAndClientWithoutWalletAreRejected() {
        assertThat(charge("nobody", "0.1").payment().getStatus()).isEqualTo(PaymentStatus.CLIENT_NOT_FOUND);

        when(wallet.walletExists("alice-wallet")).thenReturn(false);
        assertThat(charge("0.1").payment().getStatus()).isEqualTo(PaymentStatus.WALLET_NOT_FOUND);
        verify(wallet, never()).transfer(any());
    }

    @Test
    void blockedClientIsRejectedWithoutTouchingTheWallet() {
        when(clientData.getClientData(any()))
                .thenReturn(Optional.of(new ClientData("alice", "Alice", ClientStatus.BLOCKED)));

        PaymentResponse payment = charge("0.1").payment();

        assertThat(payment.getFailureCode()).isEqualTo(FailureCode.CLIENT_REJECTED);
        verify(wallet, never()).getBalance(any(), any());
    }

    @Test
    void notEnoughMoneyEndsAsInsufficientFunds() {
        PaymentResponse payment = charge("5").payment();

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.INSUFFICIENT_FUNDS);
        assertThat(payment.getHistory().getLast().getReason())
                .isEqualTo("INSUFFICIENT_FUNDS: balance 1.00000000 BTC is less than 5.00000000 BTC");
        verify(wallet, never()).transfer(any());
    }

    @Test
    void clientDataTimeoutFailsSafelyWithoutTouchingTheWallet() {
        when(clientData.getClientData(any())).thenThrow(new ProviderUnavailableException("timeout"));

        PaymentResponse payment = charge("0.1").payment();

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureCode()).isEqualTo(FailureCode.PROVIDER_UNAVAILABLE);
        verify(wallet, never()).transfer(any());
    }

    @Test
    void walletRejectionEndsAsFailedWithNothingCharged() {
        when(wallet.transfer(any())).thenThrow(new TransferRejectedException("fee too high"));

        assertThat(charge("0.1").payment().getFailureCode()).isEqualTo(FailureCode.TRANSFER_REJECTED);
    }

    @Test
    void balanceThatDoesNotCoverTheNetworkFeeEndsAsInsufficientFunds() {
        when(wallet.getBalance(eq("alice-wallet"), any())).thenReturn(new BigDecimal("0.1"));
        when(wallet.transfer(any()))
                .thenThrow(new TransferRejectedException("not enough funds for the amount plus the network fee", true));

        PaymentResponse payment = charge("0.1").payment(); // balance = amount, but the fee comes on top

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.INSUFFICIENT_FUNDS);
        assertThat(payment.getFailureCode()).isEqualTo(FailureCode.INSUFFICIENT_FUNDS);
        assertThat(payment.getHistory().getLast().getReason()).contains("network fee");
    }

    @Test
    void paymentInterruptedBeforeTheTransferIsClosedAfterTheTimeout() {
        // The app "crashed" while asking the client-data service: the payment stays CLIENT_DATA_REQUESTED.
        when(clientData.getClientData(any())).thenThrow(new IllegalStateException("app stopped"));
        assertThatThrownBy(() -> charge("0.1")).isInstanceOf(IllegalStateException.class);
        Long id = store.byId(1L).getId();
        assertThat(store.byId(id).getStatus()).isEqualTo(PaymentStatus.CLIENT_DATA_REQUESTED);

        clock.advance(Duration.ofSeconds(30));
        confirmations.processPendingPayments();
        assertThat(store.byId(id).getStatus()).isEqualTo(PaymentStatus.CLIENT_DATA_REQUESTED); // too early

        clock.advance(Duration.ofMinutes(3));
        confirmations.processPendingPayments();
        assertThat(store.byId(id).getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(store.byId(id).getFailureCode()).isEqualTo(FailureCode.PROCESSING_INTERRUPTED);
        verify(wallet, never()).transfer(any());
    }

    @Test
    void lostTransferAnswerIsNeverGuessedAndIsRecoveredLater() {
        when(wallet.transfer(any())).thenThrow(new ProviderUnavailableException("read timeout"));

        PaymentResponse payment = charge("0.1").payment();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.WITHDRAWING); // unknown result: no guessing

        // Later the job finds the transfer in the wallet by our payment id and finishes the payment.
        when(wallet.findTransferByReference("alice-wallet", String.valueOf(payment.getId())))
                .thenReturn(Optional.of("tx-9"));
        when(wallet.getTransactionStatus("alice-wallet", "tx-9")).thenReturn(TransactionStatus.confirmations(1));
        clock.advance(Duration.ofMinutes(3));
        confirmations.processPendingPayments();

        assertThat(store.byId(payment.getId()).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(store.byId(payment.getId()).getTxId()).isEqualTo("tx-9");
    }

    @Test
    void lostTransferThatNeverHappenedEndsAsFailed() {
        when(wallet.transfer(any())).thenThrow(new ProviderUnavailableException("read timeout"));
        PaymentResponse payment = charge("0.1").payment();
        when(wallet.findTransferByReference(anyString(), anyString())).thenReturn(Optional.empty());

        clock.advance(Duration.ofMinutes(3));
        confirmations.processPendingPayments();

        assertThat(store.byId(payment.getId()).getFailureCode()).isEqualTo(FailureCode.TRANSFER_REJECTED);
    }

    @Test
    void stuckPaymentIsNotTouchedBeforeTheTimeout() {
        when(wallet.transfer(any())).thenThrow(new ProviderUnavailableException("read timeout"));
        PaymentResponse payment = charge("0.1").payment();

        clock.advance(Duration.ofSeconds(30));
        confirmations.processPendingPayments();

        assertThat(store.byId(payment.getId()).getStatus()).isEqualTo(PaymentStatus.WITHDRAWING);
        verify(wallet, never()).findTransferByReference(any(), any());
    }

    @Test
    void blockchainPaymentWaitsForConfirmationsInBackground() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus("alice-wallet", "tx-1"))
                .thenReturn(TransactionStatus.confirmations(0), TransactionStatus.confirmations(1));

        PaymentResponse payment = charge("0.1").payment();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CONFIRMING);

        clock.advance(Duration.ofSeconds(10));
        confirmations.processPendingPayments();

        assertThat(store.byId(payment.getId()).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void droppedTransactionEndsAsFailed() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus("alice-wallet", "tx-1"))
                .thenReturn(TransactionStatus.confirmations(0), TransactionStatus.droppedTransaction());

        PaymentResponse payment = charge("0.1").payment();
        confirmations.processPendingPayments();

        assertThat(store.byId(payment.getId()).getFailureCode()).isEqualTo(FailureCode.TRANSACTION_DROPPED);
    }

    @Test
    void walletDownDuringConfirmationCheckIsRetriedLater() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus("alice-wallet", "tx-1"))
                .thenThrow(new ProviderUnavailableException("down"))
                .thenReturn(TransactionStatus.confirmations(1));

        PaymentResponse payment = charge("0.1").payment();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CONFIRMING);

        confirmations.processPendingPayments();
        assertThat(store.byId(payment.getId()).getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void sameKeySameBodyReturnsStoredPaymentAndChargesOnce() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus(any(), any())).thenReturn(TransactionStatus.confirmations(1));
        ChargeRequest request = request("alice", "0.1");

        ChargeResult first = service.charge(MERCHANT, "key-1", request);
        ChargeResult second = service.charge(MERCHANT, "key-1", request);

        assertThat(second.replayed()).isTrue();
        assertThat(second.payment().getId()).isEqualTo(first.payment().getId());
        verify(wallet, times(1)).transfer(any());
    }

    @Test
    void sameKeyDifferentBodyIsRejected() {
        when(wallet.transfer(any())).thenReturn("tx-1");
        when(wallet.getTransactionStatus(any(), any())).thenReturn(TransactionStatus.confirmations(1));
        service.charge(MERCHANT, "key-2", request("alice", "0.1"));

        assertThatThrownBy(() -> service.charge(MERCHANT, "key-2", request("alice", "0.2")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("key-2");
    }

    @Test
    void invalidInputIsRejectedBeforeAnythingIsSaved() {
        assertThatThrownBy(() -> service.charge(MERCHANT, " ", request("alice", "0.1")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Idempotency-Key");
        ChargeRequest doge = request("alice", "0.1");
        doge.setCurrency("DOGE");
        assertThatThrownBy(() -> service.charge(MERCHANT, "k", doge)).hasMessage("Unsupported currency: DOGE");
        assertThatThrownBy(() -> service.charge(MERCHANT, "k", request("alice", "0.000000001")))
                .isInstanceOf(BadRequestException.class);
        verify(store.payments, never()).saveAndFlush(any());
    }

    @Test
    void paymentOfAnotherMerchantIsNotFound() {
        when(store.payments.findByIdAndMerchant_IdAndDeletedFalse(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L, 1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Payment 99 not found");
    }

    private ChargeResult charge(String amount) {
        return charge("alice", amount);
    }

    private ChargeResult charge(String clientId, String amount) {
        return service.charge(MERCHANT, UUID.randomUUID().toString(), request(clientId, amount));
    }

    private static ChargeRequest request(String clientId, String amount) {
        return ChargeRequest.builder()
                .clientId(clientId)
                .amount(new BigDecimal(amount))
                .currency("BTC")
                .build();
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
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
