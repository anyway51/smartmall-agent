package com.smartmall.agent.knowledge;

import java.util.List;
import java.util.Map;

interface KnowledgeVectorDatabase {

    void ensureCollection(int dimensions);

    Map<String, KnowledgePointManifest> manifests();

    void upsert(List<KnowledgeVectorPoint> points);

    void delete(List<String> pointIds);

    List<KnowledgeVectorSearchResult> search(float[] queryVector, int limit, double minimumScore);
}
