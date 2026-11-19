package com.smartmall.agent.knowledge;

record KnowledgeChunk(
        String id,
        String documentId,
        String title,
        String section,
        String sectionPath,
        int chunkIndex,
        String source,
        String version,
        String updatedAt,
        String content,
        String contentHash) {

    String embeddingText() {
        return title + "\n" + sectionPath + "\n" + content;
    }

    String indexHash() {
        return KnowledgeHashing.sha256(documentId + '\n' + title + '\n' + sectionPath + '\n'
                + chunkIndex + '\n' + source + '\n' + version + '\n' + updatedAt + '\n' + contentHash);
    }
}
