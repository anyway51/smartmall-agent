package com.smartmall.agent.safety;

import com.smartmall.agent.config.AgentRuntimeProperties;
import com.smartmall.agent.observability.AgentMetrics;
import com.smartmall.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AgentRateLimitService {

    private static final Logger log = LoggerFactory.getLogger(AgentRateLimitService.class);
    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final AgentRuntimeProperties properties;
    private final AgentMetrics metrics;

    public AgentRateLimitService(
            StringRedisTemplate redisTemplate,
            AgentRuntimeProperties properties,
            AgentMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.metrics = metrics;
    }

    public void check(long userId) {
        if (!properties.isRateLimitEnabled()) {
            return;
        }
        String key = properties.getRateLimitKeyPrefix() + userId;
        try {
            Long count = redisTemplate.execute(
                    INCREMENT_WITH_TTL,
                    List.of(key),
                    Long.toString(properties.getRateLimitWindow().toMillis()));
            if (count != null && count > properties.getRequestsPerWindow()) {
                throw new BusinessException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "AGENT_RATE_LIMITED",
                        "Too many Agent requests. Please wait briefly before trying again.");
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (DataAccessException exception) {
            metrics.recordRateLimitDegraded();
            log.warn("Agent rate limiter unavailable; allowing request for user {}: {}", userId, exception.getMessage());
            log.debug("Agent rate limiter failure details", exception);
        }
    }
}
