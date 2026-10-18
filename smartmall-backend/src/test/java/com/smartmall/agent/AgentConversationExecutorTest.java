package com.smartmall.agent;

import com.smartmall.agent.config.AgentMemoryProperties;
import com.smartmall.agent.memory.AgentConversationExecutor;
import com.smartmall.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentConversationExecutorTest {

    private ObjectProvider<RedissonClient> clients;
    private RedissonClient client;
    private RLock lock;
    private AgentMemoryProperties properties;
    private AgentConversationExecutor executor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        clients = mock(ObjectProvider.class);
        client = mock(RedissonClient.class);
        lock = mock(RLock.class);
        properties = new AgentMemoryProperties();
        when(clients.getIfAvailable()).thenReturn(client);
        when(client.getLock("smartmall:lock:agent:conversation:2:conversation-123")).thenReturn(lock);
        executor = new AgentConversationExecutor(clients, properties);
    }

    @Test
    void shouldSerializeWorkForOneConversationAndReleaseLock() throws Exception {
        when(lock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        String result = executor.execute(2L, "conversation-123", () -> "done");

        assertThat(result).isEqualTo("done");
        verify(lock).unlock();
    }

    @Test
    void shouldRejectOverlappingTurnWhenLockCannotBeAcquired() throws Exception {
        when(lock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(false);

        assertThatThrownBy(() -> executor.execute(2L, "conversation-123", () -> "not run"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(409);
                    assertThat(exception.getCode()).isEqualTo("AGENT_CONVERSATION_BUSY");
                });
    }

    @Test
    void shouldContinueWithoutMemoryLockWhenRedissonIsUnavailable() {
        when(clients.getIfAvailable()).thenReturn(null);

        assertThat(executor.execute(2L, "conversation-123", () -> "single turn"))
                .isEqualTo("single turn");
    }
}
