package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import com.smartmall.agent.config.AgentRerankProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@ConditionalOnProperty(prefix = "smartmall.agent.knowledge", name = "provider", havingValue = "qdrant")
class QdrantKnowledgeIndex implements KnowledgeIndex {

    private static final Logger log = LoggerFactory.getLogger(QdrantKnowledgeIndex.class);

    private final KnowledgeEmbeddingClient embeddingClient;
    private final KnowledgeVectorDatabase vectorDatabase;
    private final KnowledgeKeywordIndex keywordIndex;
    private final KnowledgeReranker reranker;
    private final AgentKnowledgeProperties knowledgeProperties;
    private final AgentRerankProperties rerankProperties;

    QdrantKnowledgeIndex(
            KnowledgeEmbeddingClient embeddingClient,
            KnowledgeVectorDatabase vectorDatabase,
            KnowledgeKeywordIndex keywordIndex,
            KnowledgeReranker reranker,
            AgentKnowledgeProperties knowledgeProperties,
            AgentRerankProperties rerankProperties) {
        this.embeddingClient = embeddingClient;
        this.vectorDatabase = vectorDatabase;
        this.keywordIndex = keywordIndex;
        this.reranker = reranker;
        this.knowledgeProperties = knowledgeProperties;
        this.rerankProperties = rerankProperties;
    }

    @Override
    public void synchronize(List<KnowledgeChunk> chunks) {
        vectorDatabase.ensureCollection(embeddingClient.dimensions());
        Map<String, KnowledgePointManifest> existing = vectorDatabase.manifests();
        List<KnowledgeChunk> changed = chunks.stream()
                .filter(chunk -> needsUpdate(chunk, existing.get(chunk.id())))
                .toList();

        if (!changed.isEmpty()) {
            List<float[]> vectors = embeddingClient.embed(changed.stream()
                    .map(KnowledgeChunk::embeddingText)
                    .toList());
            if (vectors.size() != changed.size()) {
                throw new IllegalStateException("Embedding count does not match changed knowledge chunks");
            }
            List<KnowledgeVectorPoint> points = new ArrayList<>(changed.size());
            for (int index = 0; index < changed.size(); index++) {
                points.add(new KnowledgeVectorPoint(changed.get(index), vectors.get(index), embeddingClient.model()));
            }
            vectorDatabase.upsert(points);
        }

        Set<String> currentIds = new HashSet<>();
        chunks.forEach(chunk -> currentIds.add(chunk.id()));
        List<String> staleIds = existing.keySet().stream()
                .filter(id -> !currentIds.contains(id))
                .toList();
        vectorDatabase.delete(staleIds);
        keywordIndex.synchronize(chunks);
        log.info("Synchronized SmartMall knowledge index: total={}, upserted={}, deleted={}",
                chunks.size(), changed.size(), staleIds.size());
    }

    @Override
    public List<KnowledgeMatch> search(String query, int limit, double minimumScore) {
        KnowledgeSearchStrategy strategy = rerankProperties.isEnabled()
                ? KnowledgeSearchStrategy.HYBRID_RERANK
                : KnowledgeSearchStrategy.DENSE;
        return search(query, limit, minimumScore, strategy);
    }

    @Override
    public List<KnowledgeMatch> search(
            String query,
            int limit,
            double minimumScore,
            KnowledgeSearchStrategy strategy) {
        float[] queryVector = embeddingClient.embed(query);
        int vectorLimit = Math.max(limit, knowledgeProperties.getVectorCandidateLimit());
        List<KnowledgeVectorSearchResult> vectorResults = vectorDatabase.search(
                queryVector, vectorLimit, minimumScore);
        if (strategy == KnowledgeSearchStrategy.DENSE) {
            return vectorResults.stream().limit(limit).map(KnowledgeVectorSearchResult::toMatch).toList();
        }

        int keywordLimit = Math.max(limit, knowledgeProperties.getKeywordCandidateLimit());
        List<KnowledgeKeywordSearchResult> keywordResults = keywordIndex.search(query, keywordLimit);
        List<Candidate> candidates = fuse(vectorResults, keywordResults);
        if (candidates.isEmpty()) {
            return List.of();
        }

        int candidateLimit = Math.max(limit, rerankProperties.getCandidateLimit());
        List<Candidate> selected = candidates.stream().limit(candidateLimit).toList();
        if (strategy == KnowledgeSearchStrategy.HYBRID) {
            return selected.stream().limit(limit).map(Candidate::toFusionMatch).toList();
        }
        try {
            List<KnowledgeRerankResult> reranked = reranker.rerank(
                    query,
                    selected.stream().map(Candidate::toRerankDocument).toList(),
                    limit);
            return reranked.stream()
                    .filter(result -> result.score() >= rerankProperties.getMinScore())
                    .map(result -> selected.get(result.index()).toMatch(result.score()))
                    .toList();
        } catch (RuntimeException exception) {
            log.warn("Knowledge reranking failed; using dense retrieval fallback: {}", exception.getMessage());
            log.debug("Knowledge reranking failure details", exception);
            return vectorResults.stream().limit(limit).map(KnowledgeVectorSearchResult::toMatch).toList();
        }
    }

    private List<Candidate> fuse(
            List<KnowledgeVectorSearchResult> vectorResults,
            List<KnowledgeKeywordSearchResult> keywordResults) {
        Map<String, CandidateAccumulator> candidates = new LinkedHashMap<>();
        int rrfConstant = Math.max(1, knowledgeProperties.getRrfConstant());
        for (int index = 0; index < vectorResults.size(); index++) {
            KnowledgeVectorSearchResult result = vectorResults.get(index);
            candidates.computeIfAbsent(result.id(), ignored -> CandidateAccumulator.from(result))
                    .addVector(result.score(), reciprocalRank(rrfConstant, index));
        }
        for (int index = 0; index < keywordResults.size(); index++) {
            KnowledgeKeywordSearchResult result = keywordResults.get(index);
            candidates.computeIfAbsent(result.chunk().id(), ignored -> CandidateAccumulator.from(result.chunk()))
                    .addKeyword(result.score(), reciprocalRank(rrfConstant, index));
        }
        return candidates.values().stream()
                .map(CandidateAccumulator::toCandidate)
                .sorted(Comparator.comparingDouble(Candidate::fusionScore).reversed()
                        .thenComparing(Candidate::id))
                .toList();
    }

    private double reciprocalRank(int constant, int zeroBasedRank) {
        return 1d / (constant + zeroBasedRank + 1d);
    }

    private boolean needsUpdate(KnowledgeChunk chunk, KnowledgePointManifest manifest) {
        return manifest == null
                || !chunk.indexHash().equals(manifest.indexHash())
                || !embeddingClient.model().equals(manifest.embeddingModel());
    }

    private record Candidate(
            String id,
            String title,
            String section,
            String source,
            String content,
            Double vectorScore,
            Double keywordScore,
            double fusionScore) {

        KnowledgeRerankDocument toRerankDocument() {
            return new KnowledgeRerankDocument(id, title + "\n" + section + "\n" + content);
        }

        KnowledgeMatch toMatch(double rerankScore) {
            double rounded = Math.round(rerankScore * 10_000d) / 10_000d;
            return new KnowledgeMatch(
                    title, section, source, content, rounded, vectorScore, keywordScore, rounded);
        }

        KnowledgeMatch toFusionMatch() {
            double rounded = Math.round(fusionScore * 10_000d) / 10_000d;
            return new KnowledgeMatch(
                    title, section, source, content, rounded, vectorScore, keywordScore, null);
        }
    }

    private static final class CandidateAccumulator {

        private final String id;
        private final String title;
        private final String section;
        private final String source;
        private final String content;
        private Double vectorScore;
        private Double keywordScore;
        private double fusionScore;

        private CandidateAccumulator(
                String id,
                String title,
                String section,
                String source,
                String content) {
            this.id = id;
            this.title = title;
            this.section = section;
            this.source = source;
            this.content = content;
        }

        static CandidateAccumulator from(KnowledgeVectorSearchResult result) {
            return new CandidateAccumulator(
                    result.id(), result.title(), result.section(), result.source(), result.content());
        }

        static CandidateAccumulator from(KnowledgeChunk chunk) {
            return new CandidateAccumulator(
                    chunk.id(), chunk.title(), chunk.section(), chunk.source(), chunk.content());
        }

        void addVector(double score, double rankScore) {
            this.vectorScore = Math.round(score * 10_000d) / 10_000d;
            this.fusionScore += rankScore;
        }

        void addKeyword(double score, double rankScore) {
            this.keywordScore = score;
            this.fusionScore += rankScore;
        }

        Candidate toCandidate() {
            return new Candidate(
                    id, title, section, source, content, vectorScore, keywordScore, fusionScore);
        }
    }
}
