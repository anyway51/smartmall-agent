package com.smartmall.agent.knowledge;

import java.util.List;

interface KnowledgeIndex {

    void synchronize(List<KnowledgeChunk> chunks);

    List<KnowledgeMatch> search(String query, int limit, double minimumScore);

    default List<KnowledgeMatch> search(
            String query,
            int limit,
            double minimumScore,
            KnowledgeSearchStrategy strategy) {
        return search(query, limit, minimumScore);
    }
}
