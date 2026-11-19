package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentEmbeddingProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
class SiliconFlowEmbeddingClient implements KnowledgeEmbeddingClient {

    private final AgentEmbeddingProperties properties;
    private final RestClient restClient;

    SiliconFlowEmbeddingClient(
            AgentEmbeddingProperties properties,
            @Qualifier("siliconFlowEmbeddingRestClient") RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    @Override
    public String model() {
        return properties.getModel();
    }

    @Override
    public int dimensions() {
        return properties.getDimensions();
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        validateConfiguration();
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }

        int batchSize = Math.max(1, Math.min(128, properties.getBatchSize()));
        List<float[]> embeddings = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += batchSize) {
            int end = Math.min(texts.size(), start + batchSize);
            embeddings.addAll(embedBatch(texts.subList(start, end)));
        }
        return List.copyOf(embeddings);
    }

    private List<float[]> embedBatch(List<String> texts) {
        EmbeddingResponse response = restClient.post()
                .uri("/embeddings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getApiKey())
                .body(Map.of("model", properties.getModel(), "input", texts))
                .retrieve()
                .body(EmbeddingResponse.class);
        if (response == null || response.data() == null || response.data().size() != texts.size()) {
            throw new IllegalStateException("Embedding provider returned an unexpected number of vectors");
        }

        List<EmbeddingData> ordered = response.data().stream()
                .sorted(Comparator.comparingInt(EmbeddingData::index))
                .toList();
        List<float[]> result = new ArrayList<>(ordered.size());
        for (EmbeddingData data : ordered) {
            if (data.embedding() == null || data.embedding().length != properties.getDimensions()) {
                throw new IllegalStateException("Embedding dimensions do not match SMARTMALL_EMBEDDING_DIMENSIONS");
            }
            result.add(data.embedding());
        }
        return result;
    }

    private void validateConfiguration() {
        if (!StringUtils.hasText(properties.getApiKey())) {
            throw new IllegalStateException("SMARTMALL_EMBEDDING_API_KEY is required for the Qdrant knowledge provider");
        }
        if (!StringUtils.hasText(properties.getModel())) {
            throw new IllegalStateException("SMARTMALL_EMBEDDING_MODEL must not be blank");
        }
        if (properties.getDimensions() <= 0) {
            throw new IllegalStateException("SMARTMALL_EMBEDDING_DIMENSIONS must be positive");
        }
    }

    private record EmbeddingResponse(List<EmbeddingData> data) {
    }

    private record EmbeddingData(int index, float[] embedding) {
    }
}
