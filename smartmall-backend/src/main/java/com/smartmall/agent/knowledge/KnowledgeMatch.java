package com.smartmall.agent.knowledge;

public record KnowledgeMatch(
        String title,
        String section,
        String source,
        String content,
        double score) {

    public KnowledgeCitation citation() {
        return new KnowledgeCitation(title, section, source, score);
    }
}
