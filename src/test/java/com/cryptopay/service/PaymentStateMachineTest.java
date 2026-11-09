package com.cryptopay.service;

import static com.cryptopay.db.enums.PaymentStatus.BALANCE_CHECKING;
import static com.cryptopay.db.enums.PaymentStatus.CLIENT_CHECKING;
import static com.cryptopay.db.enums.PaymentStatus.CLIENT_DATA_REQUESTED;
import static com.cryptopay.db.enums.PaymentStatus.CLIENT_NOT_FOUND;
import static com.cryptopay.db.enums.PaymentStatus.CONFIRMING;
import static com.cryptopay.db.enums.PaymentStatus.CREATED;
import static com.cryptopay.db.enums.PaymentStatus.FAILED;
import static com.cryptopay.db.enums.PaymentStatus.INSUFFICIENT_FUNDS;
import static com.cryptopay.db.enums.PaymentStatus.SUCCEEDED;
import static com.cryptopay.db.enums.PaymentStatus.WALLET_NOT_FOUND;
import static com.cryptopay.db.enums.PaymentStatus.WITHDRAWING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.exception.IllegalPaymentTransitionException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Checks every (from, to) pair against an independent copy of the payment state diagram,
 * so any change to the transition table must be deliberate.
 */
class PaymentStateMachineTest {

    private static final Map<PaymentStatus, Set<PaymentStatus>> EXPECTED = Map.of(
            CREATED, EnumSet.of(CLIENT_CHECKING, FAILED),
            CLIENT_CHECKING, EnumSet.of(CLIENT_NOT_FOUND, WALLET_NOT_FOUND, CLIENT_DATA_REQUESTED, FAILED),
            CLIENT_DATA_REQUESTED, EnumSet.of(BALANCE_CHECKING, FAILED),
            BALANCE_CHECKING, EnumSet.of(INSUFFICIENT_FUNDS, WITHDRAWING, FAILED),
            WITHDRAWING, EnumSet.of(CONFIRMING, INSUFFICIENT_FUNDS, FAILED),
            CONFIRMING, EnumSet.of(SUCCEEDED, FAILED));

    private final PaymentStateMachine machine = new PaymentStateMachine();

    static Stream<Arguments> allPairs() {
        return Arrays.stream(PaymentStatus.values())
                .flatMap(from -> Arrays.stream(PaymentStatus.values()).map(to -> Arguments.of(from, to)));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("allPairs")
    void allowsExactlyTheDocumentedTransitions(PaymentStatus from, PaymentStatus to) {
        boolean expected = EXPECTED.getOrDefault(from, Set.of()).contains(to);

        assertThat(machine.canTransition(from, to)).isEqualTo(expected);
        if (expected) {
            assertThatCode(() -> machine.assertTransition(from, to)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> machine.assertTransition(from, to))
                    .isInstanceOf(IllegalPaymentTransitionException.class)
                    .hasMessageContaining(from + " -> " + to);
        }
    }

    @Test
    void finalStatusesAreTerminal() {
        assertThat(EnumSet.allOf(PaymentStatus.class).stream().filter(machine::isTerminal))
                .containsExactlyInAnyOrder(CLIENT_NOT_FOUND, WALLET_NOT_FOUND, INSUFFICIENT_FUNDS, SUCCEEDED, FAILED);
    }

    @Test
    void withdrawingHasNoShortcutToSucceeded() {
        // Success is only possible after the transfer was sent and confirmed.
        assertThat(machine.canTransition(WITHDRAWING, SUCCEEDED)).isFalse();
        assertThat(machine.canTransition(BALANCE_CHECKING, SUCCEEDED)).isFalse();
    }

    @Test
    void nullStatusesAreNeverAllowed() {
        assertThat(machine.canTransition(null, CREATED)).isFalse();
        assertThat(machine.canTransition(CREATED, null)).isFalse();
    }

    @Test
    void transitionTableCannotBeModifiedFromOutside() {
        assertThatThrownBy(() -> machine.allowedTargets(CREATED).add(SUCCEEDED))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
