package com.smartmall.agent.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.agent.config.AgentMemoryProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class AgentConversationMemoryService {

    private static final Logger log = LoggerFactory.getLogger(AgentConversationMemoryService.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final AgentMemoryProperties properties;

    public AgentConversationMemoryService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            AgentMemoryProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public AgentConversationState load(long userId, String conversationId) {
        if (!properties.isEnabled()) {
            return AgentConversationState.empty(userId, conversationId);
        }

        String key = properties.key(userId, conversationId);
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null) {
                return AgentConversationState.empty(userId, conversationId);
            }
            AgentConversationState state = objectMapper.readValue(json, AgentConversationState.class);
            if (state.userId() != userId || !conversationId.equals(state.conversationId())) {
                log.warn("Discarding mismatched Agent conversation state for key {}", key);
                redisTemplate.delete(key);
                return AgentConversationState.empty(userId, conversationId);
            }
            return normalize(state);
        } catch (JsonProcessingException exception) {
            log.warn("Discarding invalid Agent conversation JSON for key {}", key, exception);
            deleteQuietly(key);
        } catch (DataAccessException exception) {
            log.warn("Agent memory read failed; continuing as a single turn: {}", exception.getMessage());
            log.debug("Agent memory read failure details", exception);
        }
        return AgentConversationState.empty(userId, conversationId);
    }

    public AgentConversationState completeTurn(
            AgentConversationState previous,
            ShoppingState shoppingState,
            String userMessage,
            String assistantMessage) {
        List<AgentMessage> messages = new ArrayList<>(safeMessages(previous.recentMessages()));
        messages.add(new AgentMessage(AgentMessage.Role.USER, truncate(userMessage)));
        messages.add(new AgentMessage(AgentMessage.Role.ASSISTANT, truncate(assistantMessage)));
        messages = boundContext(messages);

        AgentConversationState updated = new AgentConversationState(
                previous.userId(),
                previous.conversationId(),
                normalizeShoppingState(shoppingState),
                List.copyOf(messages),
                previous.revision() + 1,
                Instant.now());
        save(updated);
        return updated;
    }

    public void save(AgentConversationState state) {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(
                    properties.key(state.userId(), state.conversationId()),
                    objectMapper.writeValueAsString(normalize(state)),
                    properties.getTtl());
        } catch (JsonProcessingException exception) {
            log.warn("Could not serialize Agent conversation {}", state.conversationId(), exception);
        } catch (DataAccessException exception) {
            log.warn("Agent memory write failed; response will still be returned: {}", exception.getMessage());
            log.debug("Agent memory write failure details", exception);
        }
    }

    private AgentConversationState normalize(AgentConversationState state) {
        ShoppingState shoppingState = normalizeShoppingState(state.shoppingState());
        return new AgentConversationState(
                state.userId(),
                state.conversationId(),
                shoppingState,
                List.copyOf(boundContext(safeMessages(state.recentMessages()))),
                Math.max(0, state.revision()),
                state.updatedAt() == null ? Instant.now() : state.updatedAt());
    }

    private ShoppingState normalizeShoppingState(ShoppingState state) {
        if (state == null) {
            return ShoppingState.empty();
        }
        return new ShoppingState(
                state.category(),
                state.maxBudget(),
                state.useCase(),
                state.preferences() == null ? List.of() : List.copyOf(state.preferences()),
                state.candidateSkuIds() == null ? List.of() : state.candidateSkuIds().stream()
                        .filter(id -> id != null && id > 0)
                        .distinct()
                        .limit(10)
                        .toList());
    }

    private List<AgentMessage> safeMessages(List<AgentMessage> messages) {
        if (messages == null) {
            return List.of();
        }
        return messages.stream()
                .filter(message -> message != null && message.role() != null && message.content() != null)
                .map(message -> new AgentMessage(message.role(), truncate(message.content())))
                .toList();
    }

    private List<AgentMessage> boundContext(List<AgentMessage> source) {
        int maxMessages = Math.max(0, properties.getMaxMessages());
        int maxCharacters = Math.max(0, properties.getMaxContextCharacters());
        List<AgentMessage> kept = new ArrayList<>();
        int characters = 0;
        for (int index = source.size() - 1; index >= 0 && kept.size() < maxMessages; index--) {
            AgentMessage message = source.get(index);
            if (characters + message.content().length() > maxCharacters && !kept.isEmpty()) {
                break;
            }
            kept.add(0, message);
            characters += message.content().length();
        }
        return kept;
    }

    private String truncate(String value) {
        int max = Math.max(1, properties.getMaxMessageCharacters());
        return value.length() <= max ? value : value.substring(0, max);
    }

    private void deleteQuietly(String key) {
        try {
            redisTemplate.delete(key);
        } catch (DataAccessException deleteException) {
            log.debug("Could not delete invalid Agent memory key {}", key, deleteException);
        }
    }
}
