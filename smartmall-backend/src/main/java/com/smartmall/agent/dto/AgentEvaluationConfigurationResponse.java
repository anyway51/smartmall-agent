package com.smartmall.agent.dto;

public record AgentEvaluationConfigurationResponse(
        boolean agentEnabled,
        String agentModel,
        boolean knowledgeEnabled,
        String knowledgeProvider,
        int topK,
        double minimumScore,
        String embeddingModel,
        boolean rerankEnabled,
        String rerankModel,
        int rerankCandidateLimit,
        double rerankMinimumScore) {
}
