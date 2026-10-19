package com.smartmall.agent.dto;

import com.smartmall.agent.knowledge.KnowledgeCitation;

import java.util.List;

public record AgentChatResponse(
        String answer,
        String model,
        String mode,
        String conversationId,
        AgentOrderDraftResponse orderDraft,
        List<KnowledgeCitation> knowledgeSources) {

    public AgentChatResponse(String answer, String model, String mode, String conversationId) {
        this(answer, model, mode, conversationId, null, List.of());
    }
}
