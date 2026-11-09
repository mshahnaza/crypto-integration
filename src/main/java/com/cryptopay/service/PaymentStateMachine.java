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

import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.exception.IllegalPaymentTransitionException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Single source of truth for allowed payment status transitions (the payment state diagram).
 *
 * <p>Kept as data (a table), not as if/else spread over services: one class, one reason to change (SRP),
 * and new flows such as refunds are added as new rows without touching existing ones.
 * A status without outgoing transitions is terminal.
 */
@Component
public class PaymentStateMachine {

    private final Map<PaymentStatus, Set<PaymentStatus>> transitions;

    public PaymentStateMachine() {
        this(standardTransitions());
    }

    PaymentStateMachine(Map<PaymentStatus, Set<PaymentStatus>> transitions) {
        EnumMap<PaymentStatus, Set<PaymentStatus>> copy = new EnumMap<>(PaymentStatus.class);
        for (PaymentStatus status : PaymentStatus.values()) {
            Set<PaymentStatus> targets = transitions.getOrDefault(status, Set.of());
            copy.put(
                    status,
                    targets.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(EnumSet.copyOf(targets)));
        }
        this.transitions = Collections.unmodifiableMap(copy);
    }

    private static Map<PaymentStatus, Set<PaymentStatus>> standardTransitions() {
        Map<PaymentStatus, Set<PaymentStatus>> t = new EnumMap<>(PaymentStatus.class);
        // FAILED from the early steps also covers PROCESSING_INTERRUPTED: the app stopped before the transfer.
        t.put(CREATED, EnumSet.of(CLIENT_CHECKING, FAILED));
        t.put(CLIENT_CHECKING, EnumSet.of(CLIENT_NOT_FOUND, WALLET_NOT_FOUND, CLIENT_DATA_REQUESTED, FAILED));
        t.put(CLIENT_DATA_REQUESTED, EnumSet.of(BALANCE_CHECKING, FAILED));
        t.put(BALANCE_CHECKING, EnumSet.of(INSUFFICIENT_FUNDS, WITHDRAWING, FAILED));
        // WITHDRAWING has no "timeout" exit on purpose: an unknown transfer result is resolved
        // by the recovery job asking the wallet, never by guessing.
        // INSUFFICIENT_FUNDS here = the balance covered the amount but not amount + network fee.
        t.put(WITHDRAWING, EnumSet.of(CONFIRMING, INSUFFICIENT_FUNDS, FAILED));
        t.put(CONFIRMING, EnumSet.of(SUCCEEDED, FAILED));
        // Future: t.put(SUCCEEDED, EnumSet.of(REFUND_REQUESTED)); ...
        return t;
    }

    public boolean canTransition(PaymentStatus from, PaymentStatus to) {
        return from != null && to != null && transitions.get(from).contains(to);
    }

    public void assertTransition(PaymentStatus from, PaymentStatus to) {
        if (!canTransition(from, to)) {
            throw new IllegalPaymentTransitionException(from, to);
        }
    }

    public boolean isTerminal(PaymentStatus status) {
        return transitions.get(status).isEmpty();
    }

    public Set<PaymentStatus> allowedTargets(PaymentStatus from) {
        return transitions.get(from);
    }
}
