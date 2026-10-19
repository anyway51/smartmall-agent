package com.smartmall.agent;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.tool.AgentTurnContext;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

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
        assertThat(context.finish()).contains(draft);
        assertThatThrownBy(context::requireIdentity).isInstanceOf(IllegalStateException.class);
    }
}
