package com.smartmall.agent.knowledge;

record KnowledgeChunk(
        String id,
        String title,
        String section,
        String source,
        String content,
        float[] vector) {
}
