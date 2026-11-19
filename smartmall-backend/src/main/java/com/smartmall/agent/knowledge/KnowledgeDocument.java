package com.smartmall.agent.knowledge;

record KnowledgeDocument(
        String documentId,
        String source,
        String version,
        String updatedAt,
        String markdown) {
}
