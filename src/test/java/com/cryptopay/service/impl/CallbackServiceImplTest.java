package com.cryptopay.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cryptopay.db.entity.OutboxEvent;
import com.cryptopay.db.enums.DeliveryStatus;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.db.repository.OutboxEventRepository;
import com.cryptopay.exception.CallbackDeliveryException;
import com.cryptopay.provider.CallbackSender;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class CallbackServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-05T10:00:00Z");

    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final CallbackSender sender = mock(CallbackSender.class);
    private final CallbackServiceImpl service = new CallbackServiceImpl(
            outbox,
            sender,
            new TransactionTemplate(mock(PlatformTransactionManager.class)),
            Clock.fixed(NOW, ZoneOffset.UTC));

    private static OutboxEvent event(long id, int attempts) {
        OutboxEvent e = OutboxEvent.builder()
                .paymentId(id)
                .merchantId(1L)
                .paymentStatus(PaymentStatus.SUCCEEDED)
                .callbackUrl("https://merchant.example/cb")
                .occurredAt(NOW)
                .nextAttemptAt(NOW)
                .attempts(attempts)
                .build();
        e.setId(id);
        return e;
    }

    @Test
    void deliveredEventIsMarkedSent() {
        OutboxEvent e = event(1, 0);
        when(outbox.lockDue(any(), eq(50))).thenReturn(List.of(e));

        assertThat(service.relayDueEvents()).isEqualTo(1);

        verify(sender).send(any());
        assertThat(e.getDeliveryStatus()).isEqualTo(DeliveryStatus.SENT);
        assertThat(e.getSentAt()).isEqualTo(NOW);
        assertThat(e.getAttempts()).isEqualTo(1);
        verify(outbox).save(e);
    }

    @Test
    void temporaryFailureIsRetriedLater() {
        OutboxEvent e = event(2, 2);
        when(outbox.lockDue(any(), eq(50))).thenReturn(List.of(e));
        doThrow(new CallbackDeliveryException("503", false)).when(sender).send(any());

        service.relayDueEvents();

        assertThat(e.getDeliveryStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(e.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(40));
        assertThat(e.getLastError()).isEqualTo("503");
    }

    @Test
    void permanentFailureOrTooManyAttemptsGivesUp() {
        OutboxEvent forbidden = event(3, 0);
        OutboxEvent tired = event(4, CallbackServiceImpl.MAX_ATTEMPTS - 1);
        when(outbox.lockDue(any(), eq(50))).thenReturn(List.of(forbidden, tired));
        doThrow(new CallbackDeliveryException("private network", true))
                .doThrow(new CallbackDeliveryException("timeout", false))
                .when(sender)
                .send(any());

        service.relayDueEvents();

        assertThat(forbidden.getDeliveryStatus()).isEqualTo(DeliveryStatus.GIVEN_UP);
        assertThat(tired.getDeliveryStatus()).isEqualTo(DeliveryStatus.GIVEN_UP);
    }

    @Test
    void claimedEventsGetALeaseSoNoOtherInstanceTakesThem() {
        OutboxEvent e = event(5, 0);
        when(outbox.lockDue(any(), eq(50))).thenAnswer(inv -> List.of(e));
        doThrow(new CallbackDeliveryException("x", true)).when(sender).send(any());

        service.relayDueEvents();

        verify(outbox).lockDue(NOW, 50);
    }

    @Test
    void backoffGrowsAndIsCapped() {
        assertThat(CallbackServiceImpl.backoff(1)).isEqualTo(Duration.ofSeconds(10));
        assertThat(CallbackServiceImpl.backoff(4)).isEqualTo(Duration.ofSeconds(80));
        assertThat(CallbackServiceImpl.backoff(30)).isEqualTo(Duration.ofHours(1));
    }
}
