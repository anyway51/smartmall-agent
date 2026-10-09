package com.smartmall.payment.messaging;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class PaymentMessageSender {

    private final RabbitTemplate rabbitTemplate;
    private final PaymentMessagingProperties properties;

    public PaymentMessageSender(RabbitTemplate rabbitTemplate, PaymentMessagingProperties properties) {
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    public void send(PaymentSuccessEvent event) {
        send(event, Map.of());
    }

    public void send(PaymentSuccessEvent event, Map<String, Object> headers) {
        CorrelationData correlationData = new CorrelationData(event.eventId());
        MessagePostProcessor headerProcessor = message -> {
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            headers.forEach(message.getMessageProperties()::setHeader);
            return message;
        };
        try {
            rabbitTemplate.convertAndSend(
                    properties.getExchange(),
                    properties.getRoutingKey(),
                    event,
                    headerProcessor,
                    correlationData);
            CorrelationData.Confirm confirm = correlationData.getFuture().get(
                    properties.getConfirmTimeout().toMillis(),
                    TimeUnit.MILLISECONDS);
            if (!confirm.isAck()) {
                throw new PaymentMessagePublishException(
                        "RabbitMQ negatively acknowledged the payment event: " + confirm.getReason());
            }
            if (correlationData.getReturned() != null) {
                throw new PaymentMessagePublishException(
                        "RabbitMQ returned the unroutable payment event: "
                                + correlationData.getReturned().getReplyText());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new PaymentMessagePublishException("Interrupted while awaiting RabbitMQ confirm", exception);
        } catch (ExecutionException | TimeoutException | AmqpException exception) {
            throw new PaymentMessagePublishException("Payment event publish was not confirmed", exception);
        }
    }
}
