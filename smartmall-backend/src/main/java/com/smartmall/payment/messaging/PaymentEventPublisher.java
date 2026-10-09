package com.smartmall.payment.messaging;

import com.smartmall.common.exception.BusinessException;
import com.smartmall.payment.model.Payment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class PaymentEventPublisher {

    private final PaymentMessageSender messageSender;

    public PaymentEventPublisher(PaymentMessageSender messageSender) {
        this.messageSender = messageSender;
    }

    public PaymentSuccessEvent publishSuccess(Payment payment) {
        PaymentSuccessEvent event = new PaymentSuccessEvent(
                UUID.randomUUID().toString(),
                payment.getId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getPaidAt());
        try {
            messageSender.send(event);
            return event;
        } catch (PaymentMessagePublishException exception) {
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "PAYMENT_EVENT_PUBLISH_FAILED",
                    "Payment succeeded, but its event could not be published");
        }
    }
}
