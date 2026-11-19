package com.smartmall.agent.knowledge;

import java.util.List;

interface KnowledgeReranker {

    List<KnowledgeRerankResult> rerank(String query, List<KnowledgeRerankDocument> documents, int topN);
}
