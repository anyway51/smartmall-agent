package com.smartmall.payment.outbox;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class PaymentOutboxService {

    private final PaymentOutboxMapper mapper;
    private final PaymentOutboxProperties properties;

    public PaymentOutboxService(PaymentOutboxMapper mapper, PaymentOutboxProperties properties) {
        this.mapper = mapper;
        this.properties = properties;
    }

    public List<Long> findEligibleIds(LocalDateTime now) {
        return mapper.findEligibleIds(
                now,
                now.minus(properties.getLockTimeout()),
                properties.getBatchSize());
    }

    @Transactional
    public Optional<PaymentOutboxEvent> claim(long id, String workerId, LocalDateTime now) {
        int claimed = mapper.claim(
                id,
                workerId,
                now,
                now.minus(properties.getLockTimeout()));
        if (claimed == 0) {
            return Optional.empty();
        }
        return mapper.findById(id);
    }

    @Transactional
    public void markSent(long id, String workerId, LocalDateTime sentAt) {
        if (mapper.markSent(id, workerId, sentAt) != 1) {
            throw new IllegalStateException("Outbox ownership was lost before marking event as sent: " + id);
        }
    }

    @Transactional
    public void markFailedAttempt(
            PaymentOutboxEvent event,
            String workerId,
            Throwable failure,
            LocalDateTime now) {
        int attempts = event.getAttempts() + 1;
        String status = attempts >= properties.getMaxAttempts() ? "FAILED" : "PENDING";
        LocalDateTime nextAttemptAt = now.plus(retryDelay(attempts));
        String error = abbreviate(failure.getMessage() == null
                ? failure.getClass().getSimpleName()
                : failure.getMessage());
        if (mapper.markRetry(
                event.getId(), workerId, status, attempts, nextAttemptAt, error, now) != 1) {
            throw new IllegalStateException("Outbox ownership was lost while recording failure: " + event.getId());
        }
    }

    private java.time.Duration retryDelay(int attempts) {
        long multiplier = 1L << Math.min(Math.max(attempts - 1, 0), 20);
        long delayMillis;
        try {
            delayMillis = Math.multiplyExact(properties.getRetryBaseDelay().toMillis(), multiplier);
        } catch (ArithmeticException exception) {
            delayMillis = properties.getRetryMaxDelay().toMillis();
        }
        return java.time.Duration.ofMillis(Math.min(
                delayMillis,
                properties.getRetryMaxDelay().toMillis()));
    }

    private String abbreviate(String value) {
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
