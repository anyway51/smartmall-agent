package com.smartmall.agent;

import com.smartmall.agent.config.AgentRuntimeProperties;
import com.smartmall.agent.observability.AgentMetrics;
import com.smartmall.agent.safety.AgentRateLimitService;
import com.smartmall.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentRateLimitServiceTest {

    private StringRedisTemplate redisTemplate;
    private AgentRuntimeProperties properties;
    private AgentMetrics metrics;
    private AgentRateLimitService service;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        properties = new AgentRuntimeProperties();
        properties.setRequestsPerWindow(2);
        properties.setRateLimitWindow(Duration.ofMinutes(1));
        metrics = mock(AgentMetrics.class);
        service = new AgentRateLimitService(redisTemplate, properties, metrics);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowRequestsWithinRedisWindow() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("60000"))).thenReturn(2L);

        assertThatCode(() -> service.check(7L)).doesNotThrowAnyException();
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectRequestsAboveConfiguredLimit() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("60000"))).thenReturn(3L);

        assertThatThrownBy(() -> service.check(7L))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(429);
                    assertThat(exception.getCode()).isEqualTo("AGENT_RATE_LIMITED");
                });
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldFailOpenWhenRedisIsUnavailable() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("60000")))
                .thenThrow(new DataAccessResourceFailureException("redis unavailable"));

        assertThatCode(() -> service.check(7L)).doesNotThrowAnyException();
        verify(metrics).recordRateLimitDegraded();
    }
}
