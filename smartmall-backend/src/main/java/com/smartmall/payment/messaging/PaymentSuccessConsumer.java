package com.smartmall.payment.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class PaymentSuccessConsumer {

    private final PaymentSuccessHandler handler;

    public PaymentSuccessConsumer(PaymentSuccessHandler handler) {
        this.handler = handler;
    }

    @RabbitListener(
            queues = "${smartmall.messaging.payment.queue}",
            autoStartup = "${smartmall.messaging.payment.listener-auto-startup:true}")
    public void consume(PaymentSuccessEvent event) {
        handler.handle(event);
    }
}
