package com.smartmall.payment.messaging;

import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaymentSuccessConsumerTest {

    @Mock private PaymentSuccessHandler handler;
    @Mock private PaymentMessageSender messageSender;
    @Mock private Channel channel;

    private PaymentSuccessConsumer consumer;
    private PaymentSuccessEvent event;

    @BeforeEach
    void setUp() {
        PaymentMessagingProperties properties = new PaymentMessagingProperties();
        properties.setMaxAttempts(3);
        consumer = new PaymentSuccessConsumer(handler, messageSender, properties);
        event = new PaymentSuccessEvent(
                "event-1", 10, 20, new BigDecimal("399.00"), LocalDateTime.now());
    }

    @Test
    void shouldAckSuccessfulDelivery() throws Exception {
        consumer.consume(event, delivery(11, null), channel);

        verify(channel).basicAck(11, false);
        verify(messageSender, never()).send(eq(event), org.mockito.ArgumentMatchers.anyMap());
    }

    @Test
    void shouldAckDuplicateEventWithoutProcessingItAgain() throws Exception {
        doThrow(new DuplicateKeyException("already consumed")).when(handler).handle(event);

        consumer.consume(event, delivery(12, null), channel);

        verify(channel).basicAck(12, false);
        verify(messageSender, never()).send(eq(event), org.mockito.ArgumentMatchers.anyMap());
    }

    @Test
    void shouldRepublishFailedDeliveryWithIncrementedAttemptThenAckOriginal() throws Exception {
        doThrow(new IllegalStateException("temporary failure")).when(handler).handle(event);

        consumer.consume(event, delivery(13, 1), channel);

        verify(messageSender).send(
                eq(event),
                argThat(headers -> Integer.valueOf(2).equals(
                        headers.get(PaymentSuccessConsumer.RETRY_ATTEMPT_HEADER))));
        verify(channel).basicAck(13, false);
    }

    @Test
    void shouldRejectFinalFailedDeliveryWithoutRequeueSoRabbitMqDeadLettersIt() throws Exception {
        doThrow(new IllegalStateException("permanent failure")).when(handler).handle(event);

        consumer.consume(event, delivery(14, 3), channel);

        verify(channel).basicReject(14, false);
        verify(messageSender, never()).send(eq(event), org.mockito.ArgumentMatchers.anyMap());
    }

    @Test
    void shouldRequeueOriginalWhenRetryPublishCannotBeConfirmed() throws Exception {
        doThrow(new IllegalStateException("temporary failure")).when(handler).handle(event);
        doThrow(new PaymentMessagePublishException("confirm timeout"))
                .when(messageSender)
                .send(eq(event), org.mockito.ArgumentMatchers.anyMap());

        consumer.consume(event, delivery(15, 1), channel);

        verify(channel).basicNack(15, false, true);
        verify(channel, never()).basicAck(15, false);
    }

    private Message delivery(long tag, Integer attempt) {
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(tag);
        if (attempt != null) {
            properties.setHeader(PaymentSuccessConsumer.RETRY_ATTEMPT_HEADER, attempt);
        }
        return new Message(new byte[0], properties);
    }
}
