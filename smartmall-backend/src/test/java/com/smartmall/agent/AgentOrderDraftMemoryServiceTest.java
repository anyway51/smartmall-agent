package com.smartmall.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.agent.config.AgentOrderDraftProperties;
import com.smartmall.agent.order.AgentOrderDraft;
import com.smartmall.agent.order.AgentOrderDraftMemoryService;
import com.smartmall.agent.order.AgentOrderDraftStatus;
import com.smartmall.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentOrderDraftMemoryServiceTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private ObjectMapper objectMapper;
    private AgentOrderDraftProperties properties;
    private AgentOrderDraftMemoryService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        objectMapper = new ObjectMapper().findAndRegisterModules();
        properties = new AgentOrderDraftProperties();
        properties.setTtl(Duration.ofMinutes(10));
        service = new AgentOrderDraftMemoryService(redisTemplate, objectMapper, properties);
    }

    @Test
    void shouldPersistDraftAsJsonWithScopedKeyAndTtl() {
        AgentOrderDraft draft = draft(2L, "conversation-123", "a".repeat(32));

        service.save(draft);

        verify(valueOperations).set(
                org.mockito.ArgumentMatchers.eq(
                        "smartmall:agent:order-draft:2:conversation-123:" + "a".repeat(32)),
                org.mockito.ArgumentMatchers.contains("\"status\":\"WAITING_CONFIRMATION\""),
                org.mockito.ArgumentMatchers.eq(Duration.ofMinutes(10)));
    }

    @Test
    void shouldRejectDraftWhoseOwnerDoesNotMatchScopedKey() throws Exception {
        AgentOrderDraft otherUsersDraft = draft(99L, "conversation-123", "b".repeat(32));
        when(valueOperations.get(anyString())).thenReturn(objectMapper.writeValueAsString(otherUsersDraft));

        assertThatThrownBy(() -> service.load(2L, "conversation-123", "b".repeat(32)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo("AGENT_ORDER_DRAFT_NOT_FOUND"));
        verify(redisTemplate).delete(
                "smartmall:agent:order-draft:2:conversation-123:" + "b".repeat(32));
    }

    private AgentOrderDraft draft(long userId, String conversationId, String draftId) {
        Instant now = Instant.now();
        return new AgentOrderDraft(
                draftId, userId, conversationId, 1L, 6L, "Keyboard", "Quiet",
                1, new BigDecimal("329.00"), new BigDecimal("329.00"), 10,
                AgentOrderDraftStatus.WAITING_CONFIRMATION, 1,
                "agent-order-draft:" + draftId + ":v1", null, now, now, now.plusSeconds(600));
    }
}
