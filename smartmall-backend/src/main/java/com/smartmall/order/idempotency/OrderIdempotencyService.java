package com.smartmall.order.idempotency;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class OrderIdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(OrderIdempotencyService.class);
    private static final String PROCESSING = "PROCESSING";
    private static final String COMPLETED = "COMPLETED";
    private static final String SEPARATOR = "|";

    private static final DefaultRedisScript<Long> COMPLETE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then "
                    + "redis.call('psetex', KEYS[1], ARGV[3], ARGV[2]); return 1 "
                    + "else return 0 end",
            Long.class);

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then "
                    + "return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final OrderIdempotencyProperties properties;

    public OrderIdempotencyService(
            StringRedisTemplate redisTemplate,
            OrderIdempotencyProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    public OrderIdempotencyDecision begin(long userId, String idempotencyKey, String requestHash) {
        if (!properties.isEnabled()) {
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.BYPASS, null);
        }

        String redisKey = properties.key(userId, idempotencyKey);
        String processingValue = PROCESSING + SEPARATOR + requestHash + SEPARATOR + UUID.randomUUID();
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                    redisKey, processingValue, properties.getProcessingTtl());
            if (Boolean.TRUE.equals(acquired)) {
                return OrderIdempotencyDecision.acquired(redisKey, requestHash, processingValue);
            }
            return parse(redisTemplate.opsForValue().get(redisKey), requestHash);
        } catch (DataAccessException exception) {
            log.warn("Redis idempotency reservation failed; relying on the database constraint: {}",
                    exception.getMessage());
            log.debug("Redis idempotency reservation failure details", exception);
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.BYPASS, null);
        }
    }

    public OrderIdempotencyDecision inspect(
            long userId, String idempotencyKey, String requestHash) {
        if (!properties.isEnabled()) {
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.BYPASS, null);
        }
        try {
            return parse(
                    redisTemplate.opsForValue().get(properties.key(userId, idempotencyKey)),
                    requestHash);
        } catch (DataAccessException exception) {
            log.warn("Redis idempotency lookup failed; checking MySQL instead: {}",
                    exception.getMessage());
            log.debug("Redis idempotency lookup failure details", exception);
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.BYPASS, null);
        }
    }

    public void complete(OrderIdempotencyDecision reservation, long orderId) {
        if (reservation.status() != OrderIdempotencyDecision.Status.ACQUIRED) {
            return;
        }
        String completedValue = COMPLETED + SEPARATOR + reservation.requestHash() + SEPARATOR + orderId;
        try {
            redisTemplate.execute(
                    COMPLETE_SCRIPT,
                    List.of(reservation.redisKey()),
                    reservation.processingValue(),
                    completedValue,
                    String.valueOf(properties.getCompletedTtl().toMillis()));
        } catch (DataAccessException exception) {
            log.warn("Could not mark order {} idempotency record complete: {}",
                    orderId, exception.getMessage());
            log.debug("Redis idempotency completion failure details", exception);
        }
    }

    public void release(OrderIdempotencyDecision reservation) {
        if (reservation.status() != OrderIdempotencyDecision.Status.ACQUIRED) {
            return;
        }
        try {
            redisTemplate.execute(
                    RELEASE_SCRIPT,
                    List.of(reservation.redisKey()),
                    reservation.processingValue());
        } catch (DataAccessException exception) {
            log.warn("Could not release failed order idempotency reservation: {}",
                    exception.getMessage());
            log.debug("Redis idempotency release failure details", exception);
        }
    }

    private OrderIdempotencyDecision parse(String value, String expectedHash) {
        if (value == null) {
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.ABSENT, null);
        }
        String[] parts = value.split("\\|", 3);
        if (parts.length != 3) {
            log.warn("Ignoring malformed order idempotency state");
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.BYPASS, null);
        }
        if (!expectedHash.equals(parts[1])) {
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.CONFLICT, null);
        }
        if (PROCESSING.equals(parts[0])) {
            return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.PROCESSING, null);
        }
        if (COMPLETED.equals(parts[0])) {
            try {
                return OrderIdempotencyDecision.state(
                        OrderIdempotencyDecision.Status.COMPLETED,
                        Long.parseLong(parts[2]));
            } catch (NumberFormatException exception) {
                log.warn("Ignoring malformed completed order idempotency state");
                return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.BYPASS, null);
            }
        }
        log.warn("Ignoring unknown order idempotency state {}", parts[0]);
        return OrderIdempotencyDecision.state(OrderIdempotencyDecision.Status.BYPASS, null);
    }
}
