package com.smartmall.payment.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.payment.messaging.PaymentMessageSender;
import com.smartmall.payment.messaging.PaymentSuccessEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
@ConditionalOnProperty(
        prefix = "smartmall.outbox.payment",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class PaymentOutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PaymentOutboxDispatcher.class);

    private final PaymentOutboxService outboxService;
    private final PaymentMessageSender messageSender;
    private final ObjectMapper objectMapper;
    private final String workerId = UUID.randomUUID().toString();

    public PaymentOutboxDispatcher(
            PaymentOutboxService outboxService,
            PaymentMessageSender messageSender,
            ObjectMapper objectMapper) {
        this.outboxService = outboxService;
        this.messageSender = messageSender;
        this.objectMapper = objectMapper;
    }

    @Scheduled(
            fixedDelayString = "${smartmall.outbox.payment.poll-interval-ms:500}",
            initialDelayString = "${smartmall.outbox.payment.initial-delay-ms:500}")
    public void dispatch() {
        LocalDateTime scanTime = LocalDateTime.now();
        for (Long id : outboxService.findEligibleIds(scanTime)) {
            outboxService.claim(id, workerId, LocalDateTime.now())
                    .ifPresent(this::publish);
        }
    }

    private void publish(PaymentOutboxEvent outboxEvent) {
        try {
            PaymentSuccessEvent event = deserialize(outboxEvent);
            messageSender.send(event);
            outboxService.markSent(outboxEvent.getId(), workerId, LocalDateTime.now());
            log.info("Published outbox payment event {}", outboxEvent.getEventId());
        } catch (Exception exception) {
            log.warn(
                    "Could not publish outbox payment event {} on attempt {}: {}",
                    outboxEvent.getEventId(),
                    outboxEvent.getAttempts() + 1,
                    exception.getMessage());
            try {
                outboxService.markFailedAttempt(
                        outboxEvent,
                        workerId,
                        exception,
                        LocalDateTime.now());
            } catch (Exception stateException) {
                log.error("Could not record outbox failure for event {}", outboxEvent.getEventId(), stateException);
            }
        }
    }

    private PaymentSuccessEvent deserialize(PaymentOutboxEvent event) throws JsonProcessingException {
        if (!"PAYMENT_SUCCESS".equals(event.getEventType())) {
            throw new IllegalArgumentException("Unsupported outbox event type: " + event.getEventType());
        }
        PaymentSuccessEvent payload = objectMapper.readValue(event.getPayload(), PaymentSuccessEvent.class);
        if (!event.getEventId().equals(payload.eventId())) {
            throw new IllegalStateException("Outbox event id does not match its payload");
        }
        return payload;
    }
}
