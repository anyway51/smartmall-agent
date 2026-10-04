package com.smartmall.order;

import com.smartmall.order.idempotency.OrderIdempotencyDecision;
import com.smartmall.order.idempotency.OrderIdempotencyProperties;
import com.smartmall.order.idempotency.OrderIdempotencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderIdempotencyServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    private OrderIdempotencyService service;

    @BeforeEach
    void setUp() {
        OrderIdempotencyProperties properties = new OrderIdempotencyProperties();
        properties.setProcessingTtl(Duration.ofSeconds(30));
        service = new OrderIdempotencyService(redisTemplate, properties);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void shouldAcquireFirstRequestWithSetIfAbsent() {
        when(valueOperations.setIfAbsent(
                anyString(), anyString(), org.mockito.ArgumentMatchers.any(Duration.class)))
                .thenReturn(true);

        OrderIdempotencyDecision decision = service.begin(7L, "request-123", "hash-a");

        assertThat(decision.status()).isEqualTo(OrderIdempotencyDecision.Status.ACQUIRED);
        assertThat(decision.redisKey()).isEqualTo(
                "smartmall:order:idempotency:7:request-123");
        assertThat(decision.processingValue()).startsWith("PROCESSING|hash-a|");
    }

    @Test
    void shouldRecognizeSameRequestAlreadyProcessing() {
        when(valueOperations.setIfAbsent(
                anyString(), anyString(), org.mockito.ArgumentMatchers.any(Duration.class)))
                .thenReturn(false);
        when(valueOperations.get("smartmall:order:idempotency:7:request-123"))
                .thenReturn("PROCESSING|hash-a|owner-token");

        OrderIdempotencyDecision decision = service.begin(7L, "request-123", "hash-a");

        assertThat(decision.status()).isEqualTo(OrderIdempotencyDecision.Status.PROCESSING);
    }

    @Test
    void shouldRejectSameKeyWithDifferentRequestHash() {
        when(valueOperations.setIfAbsent(
                anyString(), anyString(), org.mockito.ArgumentMatchers.any(Duration.class)))
                .thenReturn(false);
        when(valueOperations.get("smartmall:order:idempotency:7:request-123"))
                .thenReturn("COMPLETED|hash-a|101");

        OrderIdempotencyDecision decision = service.begin(7L, "request-123", "hash-b");

        assertThat(decision.status()).isEqualTo(OrderIdempotencyDecision.Status.CONFLICT);
    }

    @Test
    void shouldBypassRedisAndRelyOnDatabaseWhenRedisIsUnavailable() {
        when(valueOperations.setIfAbsent(
                anyString(), anyString(), org.mockito.ArgumentMatchers.any(Duration.class)))
                .thenThrow(new DataAccessResourceFailureException("Redis unavailable"));

        OrderIdempotencyDecision decision = service.begin(7L, "request-123", "hash-a");

        assertThat(decision.status()).isEqualTo(OrderIdempotencyDecision.Status.BYPASS);
    }
}
