package com.smartmall.agent;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.knowledge.KnowledgeCitation;
import com.smartmall.agent.observability.AgentMetrics;
import com.smartmall.agent.tool.AgentTurnContext;
import com.smartmall.agent.tool.AgentToolCallTrace;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AgentMetricsTest {

    @Test
    void shouldRecordBoundedAgentMetricsWithoutUserOrConversationTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        AgentMetrics metrics = new AgentMetrics(registry);
        AgentOrderDraftResponse draft = new AgentOrderDraftResponse(
                "a".repeat(32), "conversation-123", 4L, 6L,
                "Keyboard", "Quiet", 1, new BigDecimal("329"), new BigDecimal("329"),
                28, "WAITING_CONFIRMATION", 1, Instant.now().plusSeconds(600), null);
        AgentTurnContext.TurnResult turn = new AgentTurnContext.TurnResult(
                draft,
                List.of(new KnowledgeCitation("Rules", "Payment", "payment-policy.md", 0.8)),
                List.of(
                        new AgentToolCallTrace("search_store_knowledge", Map.of()),
                        new AgentToolCallTrace("search_store_knowledge", Map.of()),
                        new AgentToolCallTrace("prepare_order_draft", Map.of())));

        metrics.recordRequest("SUCCESS", Duration.ofMillis(25));
        metrics.recordTurn(turn);

        assertThat(registry.get("smartmall.agent.requests").tag("outcome", "SUCCESS").counter().count())
                .isEqualTo(1);
        assertThat(registry.get("smartmall.agent.tool.calls").tag("tool", "search_store_knowledge").counter().count())
                .isEqualTo(2);
        assertThat(registry.get("smartmall.agent.rag.grounded").counter().count()).isEqualTo(1);
        assertThat(registry.get("smartmall.agent.drafts.prepared").counter().count()).isEqualTo(1);
    }
}
