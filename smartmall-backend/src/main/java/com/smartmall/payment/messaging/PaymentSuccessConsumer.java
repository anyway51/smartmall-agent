package com.smartmall.payment.messaging;

import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

@Component
public class PaymentSuccessConsumer {

    static final String RETRY_ATTEMPT_HEADER = "x-smartmall-retry-attempt";

    private static final Logger log = LoggerFactory.getLogger(PaymentSuccessConsumer.class);

    private final PaymentSuccessHandler handler;
    private final PaymentMessageSender messageSender;
    private final PaymentMessagingProperties properties;

    public PaymentSuccessConsumer(
            PaymentSuccessHandler handler,
            PaymentMessageSender messageSender,
            PaymentMessagingProperties properties) {
        this.handler = handler;
        this.messageSender = messageSender;
        this.properties = properties;
    }

    @RabbitListener(
            queues = "${smartmall.messaging.payment.queue}",
            autoStartup = "${smartmall.messaging.payment.listener-auto-startup:true}")
    public void consume(PaymentSuccessEvent event, Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        int attempt = currentAttempt(message);
        try {
            handler.handle(event);
            channel.basicAck(deliveryTag, false);
        } catch (DuplicateKeyException exception) {
            log.info("Ignoring already consumed payment event {}", event.eventId());
            channel.basicAck(deliveryTag, false);
        } catch (Exception exception) {
            if (attempt < properties.getMaxAttempts()) {
                retry(event, channel, deliveryTag, attempt, exception);
            } else {
                log.error(
                        "Payment event {} failed after {} attempts; rejecting to DLQ",
                        event.eventId(),
                        attempt,
                        exception);
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private void retry(
            PaymentSuccessEvent event,
            Channel channel,
            long deliveryTag,
            int attempt,
            Exception processingException) throws IOException {
        int nextAttempt = attempt + 1;
        try {
            messageSender.send(event, Map.of(RETRY_ATTEMPT_HEADER, nextAttempt));
            log.warn(
                    "Payment event {} failed on attempt {}; republished for attempt {}: {}",
                    event.eventId(),
                    attempt,
                    nextAttempt,
                    processingException.getMessage());
            channel.basicAck(deliveryTag, false);
        } catch (PaymentMessagePublishException publishException) {
            log.error(
                    "Could not republish payment event {}; requeueing original delivery",
                    event.eventId(),
                    publishException);
            channel.basicNack(deliveryTag, false, true);
        }
    }

    private int currentAttempt(Message message) {
        Object rawAttempt = message.getMessageProperties().getHeader(RETRY_ATTEMPT_HEADER);
        if (rawAttempt instanceof Number number) {
            return Math.max(1, number.intValue());
        }
        if (rawAttempt instanceof String string) {
            try {
                return Math.max(1, Integer.parseInt(string));
            } catch (NumberFormatException ignored) {
                return 1;
            }
        }
        return 1;
    }
}
