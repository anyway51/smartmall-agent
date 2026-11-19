package com.smartmall.agent.knowledge;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.smartmall.agent.config.AgentEmbeddingProperties;
import com.smartmall.agent.config.AgentRerankProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
class SiliconFlowKnowledgeReranker implements KnowledgeReranker {

    private final AgentRerankProperties properties;
    private final AgentEmbeddingProperties embeddingProperties;
    private final RestClient restClient;

    SiliconFlowKnowledgeReranker(
            AgentRerankProperties properties,
            AgentEmbeddingProperties embeddingProperties,
            @Qualifier("siliconFlowRerankRestClient") RestClient restClient) {
        this.properties = properties;
        this.embeddingProperties = embeddingProperties;
        this.restClient = restClient;
    }

    @Override
    public List<KnowledgeRerankResult> rerank(
            String query,
            List<KnowledgeRerankDocument> documents,
            int topN) {
        if (documents.isEmpty()) {
            return List.of();
        }
        String apiKey = effectiveApiKey();
        if (!StringUtils.hasText(apiKey)) {
            throw new IllegalStateException("A SiliconFlow API key is required when reranking is enabled");
        }
        if (!StringUtils.hasText(properties.getModel())) {
            throw new IllegalStateException("SMARTMALL_RERANK_MODEL must not be blank");
        }

        RerankResponse response = restClient.post()
                .uri("/rerank")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .body(Map.of(
                        "model", properties.getModel(),
                        "query", query,
                        "documents", documents.stream().map(KnowledgeRerankDocument::text).toList(),
                        "top_n", Math.max(1, Math.min(topN, documents.size())),
                        "return_documents", false))
                .retrieve()
                .body(RerankResponse.class);
        if (response == null || response.results() == null) {
            throw new IllegalStateException("Rerank provider returned an invalid response");
        }
        return response.results().stream()
                .filter(result -> result.index() >= 0 && result.index() < documents.size())
                .map(result -> new KnowledgeRerankResult(result.index(), round(result.relevanceScore())))
                .sorted(Comparator.comparingDouble(KnowledgeRerankResult::score).reversed())
                .toList();
    }

    private String effectiveApiKey() {
        return StringUtils.hasText(properties.getApiKey())
                ? properties.getApiKey()
                : embeddingProperties.getApiKey();
    }

    private double round(double value) {
        return Math.round(value * 10_000d) / 10_000d;
    }

    private record RerankResponse(List<RerankData> results) {
    }

    private record RerankData(int index, @JsonProperty("relevance_score") double relevanceScore) {
    }
}
