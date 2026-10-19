package com.smartmall.agent.dto;

public record AgentChatResponse(
        String answer,
        String model,
        String mode,
        String conversationId,
        AgentOrderDraftResponse orderDraft) {

    public AgentChatResponse(String answer, String model, String mode, String conversationId) {
        this(answer, model, mode, conversationId, null);
    }
}
