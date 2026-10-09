package com.smartmall.payment.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.payment.messaging.PaymentMessagePublishException;
import com.smartmall.payment.messaging.PaymentMessageSender;
import com.smartmall.payment.messaging.PaymentSuccessEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentOutboxDispatcherTest {

    @Mock private PaymentOutboxService outboxService;
    @Mock private PaymentMessageSender messageSender;

    private PaymentOutboxDispatcher dispatcher;
    private PaymentOutboxEvent outboxEvent;

    @BeforeEach
    void setUp() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        PaymentSuccessEvent event = new PaymentSuccessEvent(
                "event-1", 11, 22, new BigDecimal("399.00"), LocalDateTime.now());
        outboxEvent = new PaymentOutboxEvent();
        outboxEvent.setId(1L);
        outboxEvent.setEventId(event.eventId());
        outboxEvent.setEventType("PAYMENT_SUCCESS");
        outboxEvent.setPayload(objectMapper.writeValueAsString(event));
        outboxEvent.setAttempts(0);
        dispatcher = new PaymentOutboxDispatcher(outboxService, messageSender, objectMapper);
        when(outboxService.findEligibleIds(any(LocalDateTime.class))).thenReturn(List.of(1L));
        when(outboxService.claim(eq(1L), anyString(), any(LocalDateTime.class)))
                .thenReturn(Optional.of(outboxEvent));
    }

    @Test
    void shouldConfirmPublishBeforeMarkingOutboxSent() {
        dispatcher.dispatch();

        verify(messageSender).send(any(PaymentSuccessEvent.class));
        verify(outboxService).markSent(eq(1L), anyString(), any(LocalDateTime.class));
        verify(outboxService, never()).markFailedAttempt(any(), anyString(), any(), any());
    }

    @Test
    void shouldKeepEventForRetryWhenPublishFails() {
        PaymentMessagePublishException failure = new PaymentMessagePublishException("broker unavailable");
        org.mockito.Mockito.doThrow(failure).when(messageSender).send(any(PaymentSuccessEvent.class));

        dispatcher.dispatch();

        verify(outboxService, never()).markSent(eq(1L), anyString(), any(LocalDateTime.class));
        verify(outboxService).markFailedAttempt(
                eq(outboxEvent), anyString(), eq(failure), any(LocalDateTime.class));
    }
}
