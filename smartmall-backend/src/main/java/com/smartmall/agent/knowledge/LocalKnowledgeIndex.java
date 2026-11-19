package com.smartmall.agent.knowledge;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
@ConditionalOnProperty(
        prefix = "smartmall.agent.knowledge",
        name = "provider",
        havingValue = "local",
        matchIfMissing = true)
class LocalKnowledgeIndex implements KnowledgeIndex {

    private final LocalKnowledgeEmbeddingService embeddingService;
    private volatile List<EmbeddedChunk> chunks = List.of();

    LocalKnowledgeIndex(LocalKnowledgeEmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    @Override
    public void synchronize(List<KnowledgeChunk> sourceChunks) {
        this.chunks = sourceChunks.stream()
                .map(chunk -> new EmbeddedChunk(chunk, embeddingService.embed(chunk.embeddingText())))
                .toList();
    }

    @Override
    public List<KnowledgeMatch> search(String query, int limit, double minimumScore) {
        float[] queryVector = embeddingService.embed(query);
        return chunks.stream()
                .map(chunk -> toMatch(chunk.chunk(), embeddingService.cosine(queryVector, chunk.vector())))
                .filter(match -> match.score() >= minimumScore)
                .sorted(Comparator.comparingDouble(KnowledgeMatch::score).reversed()
                        .thenComparing(KnowledgeMatch::source)
                        .thenComparing(KnowledgeMatch::section))
                .limit(limit)
                .toList();
    }

    private KnowledgeMatch toMatch(KnowledgeChunk chunk, double score) {
        return new KnowledgeMatch(
                chunk.title(),
                chunk.section(),
                chunk.source(),
                chunk.content(),
                Math.round(score * 10_000d) / 10_000d);
    }

    private record EmbeddedChunk(KnowledgeChunk chunk, float[] vector) {
    }
}
