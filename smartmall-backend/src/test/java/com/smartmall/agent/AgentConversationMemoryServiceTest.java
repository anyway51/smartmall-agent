package com.smartmall.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.agent.config.AgentMemoryProperties;
import com.smartmall.agent.memory.AgentConversationMemoryService;
import com.smartmall.agent.memory.AgentConversationState;
import com.smartmall.agent.memory.AgentMessage;
import com.smartmall.agent.memory.ShoppingState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentConversationMemoryServiceTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private ObjectMapper objectMapper;
    private AgentMemoryProperties properties;
    private AgentConversationMemoryService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        objectMapper = new ObjectMapper().findAndRegisterModules();
        properties = new AgentMemoryProperties();
        properties.setTtl(Duration.ofMinutes(30));
        properties.setMaxMessages(4);
        service = new AgentConversationMemoryService(redisTemplate, objectMapper, properties);
    }

    @Test
    void shouldPersistReadableJsonWithUserScopedKeyAndTtl() throws Exception {
        AgentConversationState original = AgentConversationState.empty(2L, "conversation-123");

        AgentConversationState updated = service.completeTurn(
                original,
                new ShoppingState("KEYBOARD", null, "office", List.of("quiet"), List.of(2L, 6L)),
                "推荐键盘",
                "推荐 SKU 2");

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(
                org.mockito.ArgumentMatchers.eq("smartmall:agent:conversation:2:conversation-123"),
                json.capture(),
                org.mockito.ArgumentMatchers.eq(Duration.ofMinutes(30)));
        assertThat(json.getValue()).contains("\"conversationId\":\"conversation-123\"");
        assertThat(json.getValue()).contains("\"candidateSkuIds\":[2,6]");
        assertThat(updated.revision()).isEqualTo(1);
    }

    @Test
    void shouldLoadOnlyBoundedRecentHistory() throws Exception {
        AgentConversationState state = AgentConversationState.empty(2L, "conversation-123");
        for (int index = 0; index < 3; index++) {
            state = service.completeTurn(state, ShoppingState.empty(), "user " + index, "answer " + index);
        }
        String json = objectMapper.writeValueAsString(state);
        when(valueOperations.get(anyString())).thenReturn(json);

        AgentConversationState loaded = service.load(2L, "conversation-123");

        assertThat(loaded.recentMessages()).hasSize(4);
        assertThat(loaded.recentMessages())
                .extracting(AgentMessage::content)
                .containsExactly("user 1", "answer 1", "user 2", "answer 2");
    }

    @Test
    void shouldDiscardStateWhoseOwnerDoesNotMatchKey() throws Exception {
        AgentConversationState otherUsersState = AgentConversationState.empty(99L, "conversation-123");
        when(valueOperations.get(anyString())).thenReturn(objectMapper.writeValueAsString(otherUsersState));

        AgentConversationState loaded = service.load(2L, "conversation-123");

        assertThat(loaded.userId()).isEqualTo(2L);
        assertThat(loaded.revision()).isZero();
        verify(redisTemplate).delete("smartmall:agent:conversation:2:conversation-123");
    }
}
