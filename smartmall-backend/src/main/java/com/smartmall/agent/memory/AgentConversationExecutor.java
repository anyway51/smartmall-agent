package com.smartmall.agent.memory;

import com.smartmall.agent.config.AgentMemoryProperties;
import com.smartmall.common.exception.BusinessException;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
public class AgentConversationExecutor {

    private static final Logger log = LoggerFactory.getLogger(AgentConversationExecutor.class);

    private final ObjectProvider<RedissonClient> redissonClients;
    private final AgentMemoryProperties properties;

    public AgentConversationExecutor(
            ObjectProvider<RedissonClient> redissonClients,
            AgentMemoryProperties properties) {
        this.redissonClients = redissonClients;
        this.properties = properties;
    }

    public <T> T execute(long userId, String conversationId, Supplier<T> action) {
        if (!properties.isEnabled()) {
            return action.get();
        }
        RedissonClient client = redissonClients.getIfAvailable();
        if (client == null) {
            return action.get();
        }

        RLock lock;
        boolean acquired;
        try {
            lock = client.getLock(properties.lockKey(userId, conversationId));
            acquired = lock.tryLock(properties.getLockWaitTime().toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw busyConversation();
        } catch (RuntimeException exception) {
            log.warn("Agent conversation lock unavailable; using single-turn fallback: {}", exception.getMessage());
            log.debug("Agent conversation lock failure details", exception);
            return action.get();
        }

        if (!acquired) {
            throw busyConversation();
        }
        try {
            return action.get();
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RuntimeException exception) {
                log.warn("Could not release Agent conversation lock: {}", exception.getMessage());
                log.debug("Agent conversation unlock failure details", exception);
            }
        }
    }

    private BusinessException busyConversation() {
        return new BusinessException(
                HttpStatus.CONFLICT,
                "AGENT_CONVERSATION_BUSY",
                "This conversation is processing another message. Please retry shortly.");
    }
}
