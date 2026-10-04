package com.smartmall.order.idempotency;

public record OrderIdempotencyDecision(
        Status status,
        String redisKey,
        String requestHash,
        String processingValue,
        Long orderId) {

    public enum Status {
        ACQUIRED,
        PROCESSING,
        COMPLETED,
        CONFLICT,
        ABSENT,
        BYPASS
    }

    public static OrderIdempotencyDecision acquired(
            String redisKey, String requestHash, String processingValue) {
        return new OrderIdempotencyDecision(
                Status.ACQUIRED, redisKey, requestHash, processingValue, null);
    }

    public static OrderIdempotencyDecision state(Status status, Long orderId) {
        return new OrderIdempotencyDecision(status, null, null, null, orderId);
    }
}
