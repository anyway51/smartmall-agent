package com.smartmall.agent.order;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.agent.config.AgentOrderDraftProperties;
import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AgentOrderDraftMemoryService {

    private static final Logger log = LoggerFactory.getLogger(AgentOrderDraftMemoryService.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final AgentOrderDraftProperties properties;

    public AgentOrderDraftMemoryService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            AgentOrderDraftProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public AgentOrderDraft load(long userId, String conversationId, String draftId) {
        requireEnabled();
        String key = properties.key(userId, conversationId, draftId);
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null) {
                throw notFound();
            }
            AgentOrderDraft draft = objectMapper.readValue(json, AgentOrderDraft.class);
            if (draft.userId() != userId
                    || !conversationId.equals(draft.conversationId())
                    || !draftId.equals(draft.draftId())) {
                log.warn("Discarding mismatched Agent order draft for key {}", key);
                redisTemplate.delete(key);
                throw notFound();
            }
            if (draft.status() == null || draft.idempotencyKey() == null || draft.version() < 1) {
                log.warn("Discarding invalid Agent order draft for key {}", key);
                redisTemplate.delete(key);
                throw notFound();
            }
            if (draft.expiresAt() == null || !draft.expiresAt().isAfter(Instant.now())) {
                redisTemplate.delete(key);
                throw new BusinessException(
                        HttpStatus.GONE,
                        "AGENT_ORDER_DRAFT_EXPIRED",
                        "The order draft has expired. Ask the Agent to prepare a new draft.");
            }
            return draft;
        } catch (JsonProcessingException exception) {
            log.warn("Discarding invalid Agent order draft JSON for key {}", key, exception);
            deleteQuietly(key);
            throw notFound();
        } catch (DataAccessException exception) {
            throw storeUnavailable(exception);
        }
    }

    public void save(AgentOrderDraft draft) {
        requireEnabled();
        try {
            redisTemplate.opsForValue().set(
                    properties.key(draft.userId(), draft.conversationId(), draft.draftId()),
                    objectMapper.writeValueAsString(draft),
                    properties.getTtl());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize Agent order draft", exception);
        } catch (DataAccessException exception) {
            throw storeUnavailable(exception);
        }
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new BusinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AGENT_ORDER_DRAFT_DISABLED",
                    "Agent order drafts are disabled.");
        }
    }

    private ResourceNotFoundException notFound() {
        return new ResourceNotFoundException(
                "AGENT_ORDER_DRAFT_NOT_FOUND",
                "The order draft was not found for the current user and conversation.");
    }

    private BusinessException storeUnavailable(RuntimeException exception) {
        log.warn("Agent order draft store unavailable: {}", exception.getMessage());
        log.debug("Agent order draft store failure details", exception);
        return new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "AGENT_ORDER_DRAFT_STORE_UNAVAILABLE",
                "Order drafts are temporarily unavailable. No order was created.");
    }

    private void deleteQuietly(String key) {
        try {
            redisTemplate.delete(key);
        } catch (DataAccessException exception) {
            log.debug("Could not delete invalid Agent order draft key {}", key, exception);
        }
    }
}
