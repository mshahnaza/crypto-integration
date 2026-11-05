package com.cryptopay.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.PaymentCompleted;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.domain.PaymentStatus;
import com.cryptopay.payment.port.EventDeliveryException;
import com.cryptopay.payment.port.OutboxMessage;
import com.cryptopay.payment.port.OutboxRepository;
import com.cryptopay.payment.port.PaymentEventPublisher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxRelayServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-05T10:00:00Z");

    private final OutboxRepository outbox = mock(OutboxRepository.class);
    private final PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
    private final OutboxRelayService relay =
            new OutboxRelayService(outbox, publisher, Clock.fixed(NOW, ZoneOffset.UTC));

    private static OutboxMessage message(int attempts) {
        PaymentCompleted event = new PaymentCompleted(
                PaymentId.newId(), new MerchantId(UUID.randomUUID()), PaymentStatus.SUCCEEDED, null, NOW);
        return new OutboxMessage(UUID.randomUUID(), event, "https://merchant.example/cb", attempts);
    }

    @Test
    void deliveredEventIsMarkedSent() {
        OutboxMessage m = message(0);
        when(outbox.claimDue(any(), any(), eq(50))).thenReturn(List.of(m));

        assertThat(relay.relayDueEvents()).isEqualTo(1);

        verify(publisher).publish(m);
        verify(outbox).markSent(m.id(), NOW);
    }

    @Test
    void temporaryFailureIsRetriedLater() {
        OutboxMessage m = message(2);
        when(outbox.claimDue(any(), any(), eq(50))).thenReturn(List.of(m));
        doThrow(new EventDeliveryException("503", false)).when(publisher).publish(m);

        relay.relayDueEvents();

        verify(outbox).scheduleRetry(m.id(), "503", NOW.plusSeconds(40));
        verify(outbox, never()).markSent(any(), any());
    }

    @Test
    void permanentFailureOrTooManyAttemptsGivesUp() {
        OutboxMessage forbidden = message(0);
        OutboxMessage tired = message(OutboxRelayService.MAX_ATTEMPTS - 1);
        when(outbox.claimDue(any(), any(), eq(50))).thenReturn(List.of(forbidden, tired));
        doThrow(new EventDeliveryException("private network", true))
                .when(publisher)
                .publish(forbidden);
        doThrow(new EventDeliveryException("timeout", false)).when(publisher).publish(tired);

        relay.relayDueEvents();

        verify(outbox).markGivenUp(forbidden.id(), "private network");
        verify(outbox).markGivenUp(tired.id(), "timeout");
    }

    @Test
    void backoffGrowsAndIsCapped() {
        assertThat(OutboxRelayService.backoff(1)).isEqualTo(Duration.ofSeconds(10));
        assertThat(OutboxRelayService.backoff(4)).isEqualTo(Duration.ofSeconds(80));
        assertThat(OutboxRelayService.backoff(30)).isEqualTo(Duration.ofHours(1));
    }
}
