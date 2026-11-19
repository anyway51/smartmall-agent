package com.smartmall.agent.dto;

import com.smartmall.agent.knowledge.KnowledgeCitation;
import com.smartmall.agent.tool.AgentToolCallTrace;

import java.util.List;

public record AgentBehaviorEvaluationResponse(
        String answer,
        String model,
        String mode,
        String conversationId,
        AgentOrderDraftResponse orderDraft,
        List<KnowledgeCitation> knowledgeSources,
        List<AgentToolCallTrace> toolCalls) {
}
