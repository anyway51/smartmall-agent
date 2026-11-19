package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import com.smartmall.agent.config.AgentRerankProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QdrantKnowledgeIndexTest {

    @Test
    void shouldEmbedOnlyChangedChunksAndDeleteStalePoints() {
        Fixture fixture = fixture(false);
        KnowledgeChunk unchanged = chunk("11111111-1111-1111-1111-111111111111", "内容一");
        KnowledgeChunk changed = chunk("22222222-2222-2222-2222-222222222222", "内容二");

        when(fixture.embeddings.dimensions()).thenReturn(1024);
        when(fixture.embeddings.model()).thenReturn("BAAI/bge-m3");
        when(fixture.database.manifests()).thenReturn(Map.of(
                unchanged.id(), new KnowledgePointManifest(
                        unchanged.id(), unchanged.indexHash(), "BAAI/bge-m3"),
                changed.id(), new KnowledgePointManifest(changed.id(), "old-hash", "BAAI/bge-m3"),
                "33333333-3333-3333-3333-333333333333", new KnowledgePointManifest(
                        "33333333-3333-3333-3333-333333333333", "stale", "BAAI/bge-m3")));
        when(fixture.embeddings.embed(List.of(changed.embeddingText())))
                .thenReturn(List.of(new float[]{0.1f, 0.2f}));

        fixture.index.synchronize(List.of(unchanged, changed));

        verify(fixture.database).ensureCollection(1024);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<KnowledgeVectorPoint>> points = ArgumentCaptor.forClass(List.class);
        verify(fixture.database).upsert(points.capture());
        assertThat(points.getValue()).singleElement().satisfies(point -> {
            assertThat(point.chunk().id()).isEqualTo(changed.id());
            assertThat(point.embeddingModel()).isEqualTo("BAAI/bge-m3");
        });
        verify(fixture.database).delete(List.of("33333333-3333-3333-3333-333333333333"));
        verify(fixture.keywordIndex).synchronize(List.of(unchanged, changed));
    }

    @Test
    void shouldSkipEmbeddingWhenIndexIsAlreadyCurrent() {
        Fixture fixture = fixture(false);
        KnowledgeChunk chunk = chunk("11111111-1111-1111-1111-111111111111", "内容一");

        when(fixture.embeddings.dimensions()).thenReturn(1024);
        when(fixture.embeddings.model()).thenReturn("BAAI/bge-m3");
        when(fixture.database.manifests()).thenReturn(Map.of(
                chunk.id(), new KnowledgePointManifest(chunk.id(), chunk.indexHash(), "BAAI/bge-m3")));

        fixture.index.synchronize(List.of(chunk));

        verify(fixture.embeddings, never()).embed(anyList());
        verify(fixture.database, never()).upsert(anyList());
        verify(fixture.database).delete(List.of());
    }

    @Test
    void shouldUseDenseRetrievalWhenRerankingIsDisabled() {
        Fixture fixture = fixture(false);
        float[] queryVector = {0.1f, 0.2f};
        when(fixture.embeddings.embed("怎么退款")).thenReturn(queryVector);
        when(fixture.database.search(queryVector, 10, 0.4)).thenReturn(List.of(
                vectorResult("11111111-1111-1111-1111-111111111111", "退款规则", 0.87654)));

        List<KnowledgeMatch> result = fixture.index.search("怎么退款", 3, 0.4);

        assertThat(result).containsExactly(new KnowledgeMatch(
                "退款规则", "退款状态", "refund.md", "暂不支持退款", 0.8765));
        verify(fixture.reranker, never()).rerank(org.mockito.ArgumentMatchers.anyString(), anyList(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void shouldFuseDenseAndKeywordCandidatesThenUseRerankerOrder() {
        Fixture fixture = fixture(true);
        float[] queryVector = {0.1f, 0.2f};
        KnowledgeChunk keywordOnly = chunk(
                "22222222-2222-2222-2222-222222222222", "PENDING_PAYMENT 待支付订单说明");
        when(fixture.embeddings.embed("PENDING_PAYMENT是什么意思")).thenReturn(queryVector);
        when(fixture.database.search(queryVector, 10, 0.18)).thenReturn(List.of(
                vectorResult("11111111-1111-1111-1111-111111111111", "订单规则", 0.73)));
        when(fixture.keywordIndex.search("PENDING_PAYMENT是什么意思", 10)).thenReturn(List.of(
                new KnowledgeKeywordSearchResult(keywordOnly, 4.2)));
        when(fixture.reranker.rerank(
                org.mockito.ArgumentMatchers.eq("PENDING_PAYMENT是什么意思"),
                anyList(),
                org.mockito.ArgumentMatchers.eq(2)))
                .thenReturn(List.of(
                        new KnowledgeRerankResult(1, 0.96),
                        new KnowledgeRerankResult(0, 0.72)));

        List<KnowledgeMatch> result = fixture.index.search("PENDING_PAYMENT是什么意思", 2, 0.18);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).content()).contains("PENDING_PAYMENT");
        assertThat(result.get(0).score()).isEqualTo(0.96);
        assertThat(result.get(0).retrievalScore()).isNull();
        assertThat(result.get(0).keywordScore()).isEqualTo(4.2);
        assertThat(result.get(0).rerankScore()).isEqualTo(0.96);
        assertThat(result.get(1).retrievalScore()).isEqualTo(0.73);
    }

    @Test
    void shouldReturnRrfOrderWithoutCallingRerankerForHybridEvaluation() {
        Fixture fixture = fixture(true);
        float[] queryVector = {0.1f, 0.2f};
        KnowledgeChunk keywordOnly = chunk(
                "22222222-2222-2222-2222-222222222222", "PENDING_PAYMENT 待支付订单说明");
        when(fixture.embeddings.embed("PENDING_PAYMENT是什么意思")).thenReturn(queryVector);
        when(fixture.database.search(queryVector, 10, 0.18)).thenReturn(List.of(
                vectorResult("11111111-1111-1111-1111-111111111111", "订单规则", 0.73)));
        when(fixture.keywordIndex.search("PENDING_PAYMENT是什么意思", 10)).thenReturn(List.of(
                new KnowledgeKeywordSearchResult(keywordOnly, 4.2)));

        List<KnowledgeMatch> result = fixture.index.search(
                "PENDING_PAYMENT是什么意思", 2, 0.18, KnowledgeSearchStrategy.HYBRID);

        assertThat(result).hasSize(2);
        assertThat(result).allSatisfy(match -> assertThat(match.rerankScore()).isNull());
        assertThat(result).anySatisfy(match -> assertThat(match.keywordScore()).isEqualTo(4.2));
        verify(fixture.reranker, never()).rerank(
                org.mockito.ArgumentMatchers.anyString(), anyList(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void shouldFallBackToDenseResultsWhenRerankerFails() {
        Fixture fixture = fixture(true);
        float[] queryVector = {0.1f, 0.2f};
        when(fixture.embeddings.embed("退款")).thenReturn(queryVector);
        when(fixture.database.search(queryVector, 10, 0.18)).thenReturn(List.of(
                vectorResult("11111111-1111-1111-1111-111111111111", "退款规则", 0.81)));
        when(fixture.keywordIndex.search("退款", 10)).thenReturn(List.of());
        when(fixture.reranker.rerank(org.mockito.ArgumentMatchers.eq("退款"), anyList(),
                org.mockito.ArgumentMatchers.eq(3)))
                .thenThrow(new IllegalStateException("provider unavailable"));

        List<KnowledgeMatch> result = fixture.index.search("退款", 3, 0.18);

        assertThat(result).singleElement().satisfies(match -> {
            assertThat(match.score()).isEqualTo(0.81);
            assertThat(match.rerankScore()).isNull();
        });
    }

    private Fixture fixture(boolean rerankEnabled) {
        KnowledgeEmbeddingClient embeddings = mock(KnowledgeEmbeddingClient.class);
        KnowledgeVectorDatabase database = mock(KnowledgeVectorDatabase.class);
        KnowledgeKeywordIndex keywordIndex = mock(KnowledgeKeywordIndex.class);
        KnowledgeReranker reranker = mock(KnowledgeReranker.class);
        AgentKnowledgeProperties knowledgeProperties = new AgentKnowledgeProperties();
        knowledgeProperties.setVectorCandidateLimit(10);
        knowledgeProperties.setKeywordCandidateLimit(10);
        AgentRerankProperties rerankProperties = new AgentRerankProperties();
        rerankProperties.setEnabled(rerankEnabled);
        rerankProperties.setCandidateLimit(12);
        rerankProperties.setMinScore(0.2);
        QdrantKnowledgeIndex index = new QdrantKnowledgeIndex(
                embeddings, database, keywordIndex, reranker, knowledgeProperties, rerankProperties);
        return new Fixture(embeddings, database, keywordIndex, reranker, index);
    }

    private KnowledgeVectorSearchResult vectorResult(String id, String title, double score) {
        return new KnowledgeVectorSearchResult(
                id, title, "退款状态", "refund.md", "暂不支持退款", score);
    }

    private KnowledgeChunk chunk(String id, String content) {
        return new KnowledgeChunk(
                id,
                "doc",
                "标题",
                "章节",
                "章节",
                0,
                "source.md",
                "1.0",
                "2026-10-27",
                content,
                KnowledgeHashing.sha256(content));
    }

    private record Fixture(
            KnowledgeEmbeddingClient embeddings,
            KnowledgeVectorDatabase database,
            KnowledgeKeywordIndex keywordIndex,
            KnowledgeReranker reranker,
            QdrantKnowledgeIndex index) {
    }
}
