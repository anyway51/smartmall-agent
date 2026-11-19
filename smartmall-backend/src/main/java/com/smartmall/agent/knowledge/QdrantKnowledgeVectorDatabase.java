package com.smartmall.agent.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.agent.config.AgentQdrantProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
class QdrantKnowledgeVectorDatabase implements KnowledgeVectorDatabase {

    private final AgentQdrantProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    QdrantKnowledgeVectorDatabase(
            AgentQdrantProperties properties,
            @Qualifier("qdrantKnowledgeRestClient") RestClient restClient,
            ObjectMapper objectMapper) {
        this.properties = properties;
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void ensureCollection(int dimensions) {
        validateCollectionName();
        try {
            JsonNode response = restClient.get()
                    .uri("/collections/{collection}", properties.getCollectionName())
                    .retrieve()
                    .body(JsonNode.class);
            int existingDimensions = response == null
                    ? 0
                    : response.path("result").path("config").path("params").path("vectors").path("size").asInt(0);
            if (existingDimensions > 0 && existingDimensions != dimensions) {
                throw new IllegalStateException("Qdrant collection dimensions do not match the embedding model");
            }
        } catch (HttpClientErrorException exception) {
            if (exception.getStatusCode() != HttpStatus.NOT_FOUND) {
                throw exception;
            }
            restClient.put()
                    .uri("/collections/{collection}", properties.getCollectionName())
                    .body(Map.of("vectors", Map.of("size", dimensions, "distance", "Cosine")))
                    .retrieve()
                    .toBodilessEntity();
        }
    }

    @Override
    public Map<String, KnowledgePointManifest> manifests() {
        Map<String, KnowledgePointManifest> manifests = new LinkedHashMap<>();
        Object offset = null;
        do {
            Map<String, Object> request = new HashMap<>();
            request.put("limit", 256);
            request.put("with_payload", true);
            request.put("with_vector", false);
            if (offset != null) {
                request.put("offset", offset);
            }
            JsonNode response = restClient.post()
                    .uri("/collections/{collection}/points/scroll", properties.getCollectionName())
                    .body(request)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode result = response == null ? null : response.path("result");
            if (result == null || result.isMissingNode()) {
                break;
            }
            for (JsonNode point : result.path("points")) {
                String id = point.path("id").asText();
                JsonNode payload = point.path("payload");
                manifests.put(id, new KnowledgePointManifest(
                        id,
                        payload.path("indexHash").asText(""),
                        payload.path("embeddingModel").asText("")));
            }
            JsonNode nextOffset = result.path("next_page_offset");
            offset = nextOffset.isMissingNode() || nextOffset.isNull()
                    ? null
                    : objectMapper.convertValue(nextOffset, Object.class);
        } while (offset != null);
        return Map.copyOf(manifests);
    }

    @Override
    public void upsert(List<KnowledgeVectorPoint> points) {
        int batchSize = Math.max(1, Math.min(256, properties.getBatchSize()));
        for (int start = 0; start < points.size(); start += batchSize) {
            int end = Math.min(points.size(), start + batchSize);
            List<Map<String, Object>> payload = points.subList(start, end).stream()
                    .map(this::toPointPayload)
                    .toList();
            restClient.put()
                    .uri("/collections/{collection}/points?wait=true", properties.getCollectionName())
                    .body(Map.of("points", payload))
                    .retrieve()
                    .toBodilessEntity();
        }
    }

    @Override
    public void delete(List<String> pointIds) {
        if (pointIds.isEmpty()) {
            return;
        }
        restClient.post()
                .uri("/collections/{collection}/points/delete?wait=true", properties.getCollectionName())
                .body(Map.of("points", pointIds))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public List<KnowledgeVectorSearchResult> search(float[] queryVector, int limit, double minimumScore) {
        JsonNode response = restClient.post()
                .uri("/collections/{collection}/points/query", properties.getCollectionName())
                .body(Map.of(
                        "query", queryVector,
                        "limit", limit,
                        "score_threshold", minimumScore,
                        "with_payload", true,
                        "with_vector", false))
                .retrieve()
                .body(JsonNode.class);
        JsonNode points = response == null ? null : response.path("result").path("points");
        if (points == null || !points.isArray()) {
            return List.of();
        }

        List<KnowledgeVectorSearchResult> results = new ArrayList<>();
        for (JsonNode point : points) {
            JsonNode payload = point.path("payload");
            results.add(new KnowledgeVectorSearchResult(
                    point.path("id").asText(),
                    payload.path("title").asText(),
                    payload.path("section").asText(),
                    payload.path("source").asText(),
                    payload.path("content").asText(),
                    point.path("score").asDouble()));
        }
        return List.copyOf(results);
    }

    private Map<String, Object> toPointPayload(KnowledgeVectorPoint point) {
        KnowledgeChunk chunk = point.chunk();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("documentId", chunk.documentId());
        payload.put("title", chunk.title());
        payload.put("section", chunk.section());
        payload.put("sectionPath", chunk.sectionPath());
        payload.put("chunkIndex", chunk.chunkIndex());
        payload.put("source", chunk.source());
        payload.put("version", chunk.version());
        payload.put("updatedAt", chunk.updatedAt());
        payload.put("content", chunk.content());
        payload.put("contentHash", chunk.contentHash());
        payload.put("indexHash", chunk.indexHash());
        payload.put("embeddingModel", point.embeddingModel());
        return Map.of("id", chunk.id(), "vector", point.vector(), "payload", payload);
    }

    private void validateCollectionName() {
        String collection = properties.getCollectionName();
        if (!StringUtils.hasText(collection) || !collection.matches("[A-Za-z0-9_-]{1,128}")) {
            throw new IllegalStateException("SMARTMALL_QDRANT_COLLECTION must contain only letters, digits, '_' or '-'");
        }
    }
}
