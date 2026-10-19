package com.smartmall.agent;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.knowledge.KnowledgeCitation;
import com.smartmall.agent.tool.AgentTurnContext;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentTurnContextTest {

    @Test
    void shouldKeepTrustedIdentityAndPreparedDraftOnlyForCurrentTurn() {
        AgentTurnContext context = new AgentTurnContext();
        context.begin(2L, "conversation-123");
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
        assertThatThrownBy(context::requireIdentity).isInstanceOf(IllegalStateException.class);
    }
}
