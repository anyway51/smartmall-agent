package com.smartmall.agent.knowledge;

record KnowledgeVectorSearchResult(
        String id,
        String title,
        String section,
        String source,
        String content,
        double score) {

    KnowledgeMatch toMatch() {
        return new KnowledgeMatch(title, section, source, content, Math.round(score * 10_000d) / 10_000d);
    }
}
