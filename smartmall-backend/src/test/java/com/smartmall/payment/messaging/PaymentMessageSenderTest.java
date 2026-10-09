package com.smartmall.payment.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

@ExtendWith(MockitoExtension.class)
class PaymentMessageSenderTest {

    @Mock private RabbitTemplate rabbitTemplate;

    private PaymentMessageSender sender;
    private PaymentSuccessEvent event;

    @BeforeEach
    void setUp() {
        PaymentMessagingProperties properties = new PaymentMessagingProperties();
        properties.setConfirmTimeout(Duration.ofMillis(100));
        sender = new PaymentMessageSender(rabbitTemplate, properties);
        event = new PaymentSuccessEvent(
                "event-confirm", 1, 2, new BigDecimal("99.00"), LocalDateTime.now());
    }

    @Test
    void shouldReturnOnlyAfterBrokerAck() {
        completeConfirm(true, null, false);

        sender.send(event);
    }

    @Test
    void shouldFailWhenBrokerNacksMessage() {
        completeConfirm(false, "broker nack", false);

        assertThatThrownBy(() -> sender.send(event))
                .isInstanceOf(PaymentMessagePublishException.class)
                .hasMessageContaining("negatively acknowledged");
    }

    @Test
    void shouldFailWhenMandatoryMessageIsReturnedAsUnroutable() {
        completeConfirm(true, null, true);

        assertThatThrownBy(() -> sender.send(event))
                .isInstanceOf(PaymentMessagePublishException.class)
                .hasMessageContaining("unroutable");
    }

    private void completeConfirm(boolean ack, String reason, boolean returned) {
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(4);
            if (returned) {
                correlationData.setReturned(new ReturnedMessage(
                        new Message(new byte[0], new MessageProperties()),
                        312,
                        "NO_ROUTE",
                        "smartmall.payment.exchange",
                        "payment.success"));
            }
            correlationData.getFuture().complete(new CorrelationData.Confirm(ack, reason));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                anyString(),
                anyString(),
                any(),
                any(MessagePostProcessor.class),
                any(CorrelationData.class));
    }
}
