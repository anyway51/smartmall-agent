package com.smartmall.agent.dto;

import com.smartmall.agent.knowledge.KnowledgeCitation;
import com.smartmall.agent.knowledge.KnowledgeSearchStrategy;

import java.util.List;

public record KnowledgeEvaluationResponse(
        String query,
        KnowledgeSearchStrategy strategy,
        boolean grounded,
        List<KnowledgeCitation> matches) {
}
