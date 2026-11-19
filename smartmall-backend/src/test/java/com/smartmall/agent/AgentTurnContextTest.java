package com.smartmall.agent;

import com.smartmall.agent.config.AgentRuntimeProperties;
import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.knowledge.KnowledgeCitation;
import com.smartmall.agent.tool.AgentTurnContext;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentTurnContextTest {

    @Test
    void shouldKeepTrustedIdentityAndPreparedDraftOnlyForCurrentTurn() {
        AgentRuntimeProperties properties = new AgentRuntimeProperties();
        AgentTurnContext context = new AgentTurnContext(properties);
        context.begin(2L, "conversation-123");
        context.beforeToolCall("get_product_detail", Map.of("productId", 7L));
        AgentOrderDraftResponse draft = new AgentOrderDraftResponse(
                "a".repeat(32), "conversation-123", 4L, 6L,
                "Keyboard", "Quiet", 1, new BigDecimal("329"), new BigDecimal("329"),
                28, "WAITING_CONFIRMATION", 1, Instant.now().plusSeconds(600), null);

        assertThat(context.requireIdentity().userId()).isEqualTo(2L);
        context.recordDraft(draft);
        KnowledgeCitation citation = new KnowledgeCitation(
                "Payment", "Agent", "payment-policy.md", 0.9);
        context.recordKnowledgeSources(List.of(citation));
        AgentTurnContext.TurnResult result = context.finishTurn();
        assertThat(result.orderDraft()).isEqualTo(draft);
        assertThat(result.knowledgeSources()).containsExactly(citation);
        assertThat(result.toolNames()).containsExactly("get_product_detail");
        assertThat(result.toolCalls()).hasSize(1);
        assertThat(result.toolCalls().get(0).arguments()).containsEntry("productId", 7L);
        assertThatThrownBy(context::requireIdentity).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldStopRunawayToolLoops() {
        AgentRuntimeProperties properties = new AgentRuntimeProperties();
        properties.setMaxToolCalls(2);
        AgentTurnContext context = new AgentTurnContext(properties);
        context.begin(2L, "conversation-123");

        context.beforeToolCall("search_products");
        context.beforeToolCall("get_product_detail");

        assertThatThrownBy(() -> context.beforeToolCall("get_inventory"))
                .isInstanceOf(com.smartmall.agent.tool.AgentToolCallLimitExceededException.class);
    }
}
