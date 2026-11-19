package com.smartmall.agent.knowledge;

public record KnowledgeCitation(
        String title,
        String section,
        String source,
        double score,
        Double retrievalScore,
        Double keywordScore,
        Double rerankScore) {

    public KnowledgeCitation(String title, String section, String source, double score) {
        this(title, section, source, score, score, null, null);
    }
}
