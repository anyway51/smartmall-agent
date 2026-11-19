package com.smartmall.agent.knowledge;

import java.util.List;

record KnowledgeChunkDraft(
        String title,
        String section,
        List<String> sectionPath,
        int chunkIndex,
        String content) {
}
