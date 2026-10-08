package com.smartmall.payment.messaging;

import com.smartmall.common.exception.BusinessException;
import com.smartmall.payment.model.Payment;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class PaymentEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final PaymentMessagingProperties properties;

    public PaymentEventPublisher(RabbitTemplate rabbitTemplate, PaymentMessagingProperties properties) {
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    public PaymentSuccessEvent publishSuccess(Payment payment) {
        PaymentSuccessEvent event = new PaymentSuccessEvent(
                UUID.randomUUID().toString(),
                payment.getId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getPaidAt());
        try {
            rabbitTemplate.convertAndSend(properties.getExchange(), properties.getRoutingKey(), event);
            return event;
        } catch (AmqpException exception) {
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "PAYMENT_EVENT_PUBLISH_FAILED",
                    "Payment succeeded, but its event could not be published");
        }
    }
}
