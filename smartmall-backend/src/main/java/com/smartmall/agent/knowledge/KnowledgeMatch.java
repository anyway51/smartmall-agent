package com.smartmall.agent.knowledge;

public record KnowledgeMatch(
        String title,
        String section,
        String source,
        String content,
        double score,
        Double retrievalScore,
        Double keywordScore,
        Double rerankScore) {

    public KnowledgeMatch(
            String title,
            String section,
            String source,
            String content,
            double score) {
        this(title, section, source, content, score, score, null, null);
    }

    public KnowledgeCitation citation() {
        return new KnowledgeCitation(
                title, section, source, score, retrievalScore, keywordScore, rerankScore);
    }
}
