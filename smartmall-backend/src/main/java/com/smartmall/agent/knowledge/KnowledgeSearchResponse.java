package com.smartmall.agent.knowledge;

import java.util.List;

public record KnowledgeSearchResponse(
        String query,
        boolean grounded,
        List<KnowledgeMatch> matches) {
}
