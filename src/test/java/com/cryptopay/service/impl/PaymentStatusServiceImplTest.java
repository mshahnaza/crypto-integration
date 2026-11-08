package com.cryptopay.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.db.entity.Merchant;
import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.enums.Currency;
import com.cryptopay.db.enums.FailureCode;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.exception.IllegalPaymentTransitionException;
import com.cryptopay.service.PaymentStateMachine;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Status changes: checked by the state machine, recorded in the history, final ones raise one event. */
class PaymentStatusServiceImplTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-05T10:00:00Z"), ZoneOffset.UTC);
    private final InMemoryPaymentStore store = new InMemoryPaymentStore(clock);
    private final PaymentStatusServiceImpl service =
            new PaymentStatusServiceImpl(store.payments, store.history, store.outbox, new PaymentStateMachine(), clock);

    private Payment newPayment() {
        Merchant merchant = Merchant.builder().name("Shop").walletRef("m").build();
        merchant.setId(7L);
        return service.create(Payment.builder()
                .merchant(merchant)
                .idempotencyKey("k")
                .requestHash("a".repeat(64))
                .clientId("alice")
                .amount(new BigDecimal("0.5"))
                .currency(Currency.BTC)
                .callbackUrl("https://shop.example/cb")
                .build());
    }

    private Payment paymentIn(PaymentStatus target) {
        Payment p = newPayment();
        for (PaymentStatus step : new PaymentStatus[] {
            PaymentStatus.CLIENT_CHECKING,
            PaymentStatus.CLIENT_DATA_REQUESTED,
            PaymentStatus.BALANCE_CHECKING,
            PaymentStatus.WITHDRAWING
        }) {
            if (p.getStatus() == target) {
                return p;
            }
            p = service.move(p, step, "test");
        }
        return p;
    }

    @Test
    void newPaymentStartsCreatedWithHistoryRow() {
        Payment p = newPayment();

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.CREATED);
        assertThat(store.historyOf(p.getId())).containsExactly(PaymentStatus.CREATED);
        assertThat(store.events()).isEmpty();
    }

    @Test
    void illegalTransitionIsRejected() {
        Payment p = newPayment();

        assertThatThrownBy(() -> service.move(p, PaymentStatus.SUCCEEDED, "skip everything"))
                .isInstanceOf(IllegalPaymentTransitionException.class)
                .hasMessageContaining("CREATED -> SUCCEEDED");
        assertThat(store.historyOf(p.getId())).containsExactly(PaymentStatus.CREATED);
    }

    @ParameterizedTest(name = "{1} from {0} -> {2}")
    @CsvSource({
        "CLIENT_CHECKING, CLIENT_NOT_FOUND, CLIENT_NOT_FOUND",
        "CLIENT_CHECKING, WALLET_NOT_FOUND, WALLET_NOT_FOUND",
        "CLIENT_DATA_REQUESTED, CLIENT_REJECTED, FAILED",
        "BALANCE_CHECKING, INSUFFICIENT_FUNDS, INSUFFICIENT_FUNDS",
        "BALANCE_CHECKING, PROVIDER_UNAVAILABLE, FAILED",
        "WITHDRAWING, TRANSFER_REJECTED, FAILED"
    })
    void failureCodeDecidesFinalStatus(PaymentStatus from, FailureCode code, PaymentStatus expected) {
        Payment p = service.fail(paymentIn(from), code, "detail");

        assertThat(p.getStatus()).isEqualTo(expected);
        assertThat(p.getFailureCode()).isEqualTo(code);
    }

    @Test
    void finalStatusRaisesExactlyOneEventWithTheCallbackSnapshot() {
        Payment p = service.fail(paymentIn(PaymentStatus.BALANCE_CHECKING), FailureCode.INSUFFICIENT_FUNDS, "low");

        assertThat(store.events()).singleElement().satisfies(e -> {
            assertThat(e.getPaymentStatus()).isEqualTo(PaymentStatus.INSUFFICIENT_FUNDS);
            assertThat(e.getFailureCode()).isEqualTo(FailureCode.INSUFFICIENT_FUNDS);
            assertThat(e.getMerchantId()).isEqualTo(7L);
            assertThat(e.getCallbackUrl()).isEqualTo("https://shop.example/cb");
            assertThat(e.getPaymentId()).isEqualTo(p.getId());
        });
    }

    @Test
    void terminalPaymentCannotMove() {
        Payment failed = service.fail(paymentIn(PaymentStatus.CLIENT_CHECKING), FailureCode.CLIENT_NOT_FOUND, null);

        assertThatThrownBy(() -> service.move(failed, PaymentStatus.CLIENT_CHECKING, "again"))
                .isInstanceOf(IllegalPaymentTransitionException.class);
    }

    @Test
    void failureStatusesAndConfirmingNeedDedicatedMethods() {
        Payment p = paymentIn(PaymentStatus.WITHDRAWING);

        assertThatThrownBy(() -> service.move(p, PaymentStatus.FAILED, "x"))
                .isInstanceOf(IllegalPaymentTransitionException.class);
        assertThatThrownBy(() -> service.move(p, PaymentStatus.CONFIRMING, "x"))
                .isInstanceOf(IllegalPaymentTransitionException.class);
        assertThatThrownBy(() -> service.markTransferSent(p, " "))
                .isInstanceOf(IllegalPaymentTransitionException.class);
    }

    @Test
    void transferSentStoresTxIdAndReason() {
        Payment p = service.markTransferSent(paymentIn(PaymentStatus.WITHDRAWING), "tx-42");

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.CONFIRMING);
        assertThat(p.getTxId()).isEqualTo("tx-42");
    }
}
