package com.cryptopay.payment.domain;

import static com.cryptopay.payment.domain.PaymentStatus.BALANCE_CHECKING;
import static com.cryptopay.payment.domain.PaymentStatus.CLIENT_CHECKING;
import static com.cryptopay.payment.domain.PaymentStatus.CLIENT_DATA_REQUESTED;
import static com.cryptopay.payment.domain.PaymentStatus.CONFIRMING;
import static com.cryptopay.payment.domain.PaymentStatus.CREATED;
import static com.cryptopay.payment.domain.PaymentStatus.SUCCEEDED;
import static com.cryptopay.payment.domain.PaymentStatus.WITHDRAWING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.client.domain.ClientId;
import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.shared.domain.CurrencyRegistry;
import com.cryptopay.shared.domain.DomainValidationException;
import com.cryptopay.shared.domain.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaymentTest {

    private static final Instant T0 = Instant.parse("2026-11-04T10:00:00Z");

    private static ChargeRequest request(String amount) {
        return new ChargeRequest(
                new MerchantId(UUID.randomUUID()),
                "key-1",
                "a".repeat(64),
                new ClientId("client-42"),
                Money.of(amount, CurrencyRegistry.BTC),
                "order-7",
                null);
    }

    private static Payment newPayment() {
        return Payment.create(PaymentId.newId(), request("0.5"), T0);
    }

    private static Payment paymentIn(PaymentStatus target) {
        Payment p = newPayment();
        PaymentStatus[] path = {CLIENT_CHECKING, CLIENT_DATA_REQUESTED, BALANCE_CHECKING, WITHDRAWING};
        for (PaymentStatus step : path) {
            if (p.status() == target) {
                return p;
            }
            p.moveTo(step, "test", T0);
        }
        return p;
    }

    @Test
    void newPaymentStartsCreatedWithHistoryEntry() {
        Payment p = newPayment();

        assertThat(p.status()).isEqualTo(CREATED);
        assertThat(p.history()).singleElement().satisfies(h -> {
            assertThat(h.from()).isNull();
            assertThat(h.to()).isEqualTo(CREATED);
        });
        assertThat(p.isTerminal()).isFalse();
    }

    @Test
    void happyPathRecordsEveryStepInOrder() {
        Payment p = newPayment();
        Instant t1 = T0.plusSeconds(1);

        p.moveTo(CLIENT_CHECKING, "start", t1);
        p.moveTo(CLIENT_DATA_REQUESTED, "client and wallet found", t1);
        p.moveTo(BALANCE_CHECKING, "client active", t1);
        p.moveTo(WITHDRAWING, "enough funds", t1);
        p.markTransferSent("tx-abc", t1);
        p.moveTo(SUCCEEDED, "1 confirmation", T0.plusSeconds(60));

        assertThat(p.status()).isEqualTo(SUCCEEDED);
        assertThat(p.isSucceeded()).isTrue();
        assertThat(p.isTerminal()).isTrue();
        assertThat(p.txId()).contains("tx-abc");
        assertThat(p.failureCode()).isEmpty();
        assertThat(p.updatedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(p.history())
                .extracting(PaymentStatusChange::to)
                .containsExactly(
                        CREATED,
                        CLIENT_CHECKING,
                        CLIENT_DATA_REQUESTED,
                        BALANCE_CHECKING,
                        WITHDRAWING,
                        CONFIRMING,
                        SUCCEEDED);
        assertThat(p.history().get(5).from()).isEqualTo(WITHDRAWING);
    }

    @Test
    void illegalTransitionIsRejectedAndChangesNothing() {
        Payment p = newPayment();

        assertThatThrownBy(() -> p.moveTo(WITHDRAWING, "skip checks", T0))
                .isInstanceOf(IllegalPaymentTransitionException.class);

        assertThat(p.status()).isEqualTo(CREATED);
        assertThat(p.history()).hasSize(1);
    }

    @ParameterizedTest(name = "{1} in {0} -> {2}")
    @CsvSource({
        "CLIENT_CHECKING,       CLIENT_NOT_FOUND,     CLIENT_NOT_FOUND",
        "CLIENT_CHECKING,       WALLET_NOT_FOUND,     WALLET_NOT_FOUND",
        "CLIENT_CHECKING,       PROVIDER_UNAVAILABLE, FAILED",
        "CLIENT_DATA_REQUESTED, CLIENT_REJECTED,      FAILED",
        "BALANCE_CHECKING,      INSUFFICIENT_FUNDS,   INSUFFICIENT_FUNDS",
        "BALANCE_CHECKING,      PROVIDER_UNAVAILABLE, FAILED",
        "WITHDRAWING,           TRANSFER_REJECTED,    FAILED"
    })
    void failureCodeDecidesFinalStatus(PaymentStatus from, FailureCode code, PaymentStatus expected) {
        Payment p = paymentIn(from);

        p.fail(code, "detail", T0);

        assertThat(p.status()).isEqualTo(expected);
        assertThat(p.failureCode()).contains(code);
        assertThat(p.isTerminal()).isTrue();
        assertThat(p.history().getLast().reason()).isEqualTo(code.name() + ": detail");
    }

    @Test
    void confirmingTransactionCanBeDropped() {
        Payment p = paymentIn(WITHDRAWING);
        p.markTransferSent("tx-1", T0);

        p.fail(FailureCode.TRANSACTION_DROPPED, null, T0);

        assertThat(p.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(p.history().getLast().reason()).isEqualTo("TRANSACTION_DROPPED");
    }

    @Test
    void insufficientFundsCannotHappenAfterTransfer() {
        Payment p = paymentIn(WITHDRAWING);

        assertThatThrownBy(() -> p.fail(FailureCode.INSUFFICIENT_FUNDS, null, T0))
                .isInstanceOf(IllegalPaymentTransitionException.class);
        assertThat(p.failureCode()).isEmpty();
    }

    @Test
    void terminalPaymentCannotMove() {
        Payment p = paymentIn(BALANCE_CHECKING);
        p.fail(FailureCode.INSUFFICIENT_FUNDS, null, T0);

        assertThatThrownBy(() -> p.moveTo(WITHDRAWING, "retry", T0))
                .isInstanceOf(IllegalPaymentTransitionException.class);
    }

    @Test
    void failureStatusesAndConfirmingNeedDedicatedMethods() {
        Payment p = paymentIn(WITHDRAWING);

        assertThatThrownBy(() -> p.moveTo(PaymentStatus.FAILED, "x", T0))
                .isInstanceOf(IllegalPaymentTransitionException.class);
        assertThatThrownBy(() -> p.moveTo(CONFIRMING, "x", T0)).isInstanceOf(IllegalPaymentTransitionException.class);
        assertThatThrownBy(() -> p.markTransferSent(" ", T0)).isInstanceOf(IllegalPaymentTransitionException.class);
        assertThat(p.status()).isEqualTo(WITHDRAWING);
    }

    @Test
    void historyIsReadOnly() {
        Payment p = newPayment();

        assertThatThrownBy(() -> p.history().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void chargeRequestRejectsZeroAmountAndBlankKey() {
        assertThatThrownBy(() -> request("0")).isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> new ChargeRequest(
                        new MerchantId(UUID.randomUUID()),
                        " ",
                        "h",
                        new ClientId("c"),
                        Money.of("1", CurrencyRegistry.BTC),
                        null,
                        null))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void finalStatusRaisesExactlyOneCompletedEvent() {
        Payment p = paymentIn(WITHDRAWING);
        assertThat(p.pullNewEvents()).isEmpty();

        p.markTransferSent("tx-1", T0);
        assertThat(p.pullNewEvents()).isEmpty();
        p.moveTo(SUCCEEDED, "confirmed", T0);

        assertThat(p.pullNewEvents()).singleElement().satisfies(e -> {
            assertThat(e.paymentId()).isEqualTo(p.id());
            assertThat(e.status()).isEqualTo(SUCCEEDED);
            assertThat(e.failureCode()).isNull();
        });
        assertThat(p.pullNewEvents()).as("events are handed out once").isEmpty();
    }

    @Test
    void failureEventCarriesTheFailureCode() {
        Payment p = paymentIn(BALANCE_CHECKING);

        p.fail(FailureCode.INSUFFICIENT_FUNDS, null, T0);

        assertThat(p.pullNewEvents())
                .singleElement()
                .satisfies(e -> assertThat(e.failureCode()).isEqualTo(FailureCode.INSUFFICIENT_FUNDS));
    }

    @Test
    void callbackUrlMustBeHttp() {
        assertThatThrownBy(() -> new ChargeRequest(
                        new MerchantId(UUID.randomUUID()),
                        "k",
                        "h",
                        new ClientId("c"),
                        Money.of("1", CurrencyRegistry.BTC),
                        null,
                        "javascript:alert(1)"))
                .isInstanceOf(DomainValidationException.class);
    }
}
