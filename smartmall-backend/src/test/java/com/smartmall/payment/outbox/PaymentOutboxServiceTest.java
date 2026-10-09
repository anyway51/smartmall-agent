package com.smartmall.payment.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentOutboxServiceTest {

    @Mock private PaymentOutboxMapper mapper;

    private PaymentOutboxService service;
    private PaymentOutboxProperties properties;

    @BeforeEach
    void setUp() {
        properties = new PaymentOutboxProperties();
        properties.setMaxAttempts(3);
        properties.setRetryBaseDelay(Duration.ofSeconds(2));
        properties.setRetryMaxDelay(Duration.ofSeconds(10));
        service = new PaymentOutboxService(mapper, properties);
    }

    @Test
    void shouldReturnFirstFailureToPendingWithExponentialRetryTime() {
        PaymentOutboxEvent event = eventWithAttempts(0);
        LocalDateTime now = LocalDateTime.of(2026, 10, 9, 10, 0);
        when(mapper.markRetry(anyLong(), any(), any(), anyInt(), any(), any(), any()))
                .thenReturn(1);

        service.markFailedAttempt(event, "worker-1", new RuntimeException("Rabbit unavailable"), now);

        verify(mapper).markRetry(
                1L,
                "worker-1",
                "PENDING",
                1,
                now.plusSeconds(2),
                "Rabbit unavailable",
                now);
    }

    @Test
    void shouldMarkEventFailedAtConfiguredAttemptLimit() {
        PaymentOutboxEvent event = eventWithAttempts(2);
        LocalDateTime now = LocalDateTime.of(2026, 10, 9, 10, 0);
        when(mapper.markRetry(anyLong(), any(), any(), anyInt(), any(), any(), any()))
                .thenReturn(1);

        service.markFailedAttempt(event, "worker-1", new RuntimeException("still down"), now);

        verify(mapper).markRetry(
                1L,
                "worker-1",
                "FAILED",
                3,
                now.plusSeconds(8),
                "still down",
                now);
    }

    @Test
    void shouldUseLockTimeoutWhenSearchingForRecoverableProcessingRows() {
        properties.setLockTimeout(Duration.ofSeconds(30));
        LocalDateTime now = LocalDateTime.of(2026, 10, 9, 10, 0);

        service.findEligibleIds(now);

        ArgumentCaptor<LocalDateTime> staleBefore = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(mapper).findEligibleIds(eq(now), staleBefore.capture(), eq(properties.getBatchSize()));
        assertThat(staleBefore.getValue()).isEqualTo(now.minusSeconds(30));
    }

    private PaymentOutboxEvent eventWithAttempts(int attempts) {
        PaymentOutboxEvent event = new PaymentOutboxEvent();
        event.setId(1L);
        event.setAttempts(attempts);
        return event;
    }
}
