package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import static org.assertj.core.api.Assertions.assertThat;

class StoreKnowledgeServiceTest {

    private StoreKnowledgeService service;

    @BeforeEach
    void setUp() {
        AgentKnowledgeProperties properties = new AgentKnowledgeProperties();
        properties.setEnabled(true);
        properties.setLocationPattern("classpath*:knowledge/*.md");
        properties.setMinScore(0.18);
        LocalKnowledgeEmbeddingService embeddings = new LocalKnowledgeEmbeddingService(properties);
        LocalKnowledgeIndex index = new LocalKnowledgeIndex(embeddings);
        KnowledgeDocumentLoader loader = new KnowledgeDocumentLoader(new DefaultResourceLoader());
        KnowledgeChunker chunker = new KnowledgeChunker(properties, new ApproximateKnowledgeTokenCounter());
        service = new StoreKnowledgeService(properties, loader, chunker, index);
        service.initialize();
    }

    @Test
    void shouldIndexMarkdownSectionsAndReturnGroundedCancellationEvidence() {
        KnowledgeSearchResponse result = service.search("未支付订单会自动取消并释放库存吗", 3);

        assertThat(service.indexedChunkCount()).isGreaterThanOrEqualTo(30);
        assertThat(result.grounded()).isTrue();
        assertThat(result.matches()).isNotEmpty();
        assertThat(result.matches().get(0).source()).isEqualTo("order-policy.md");
        assertThat(result.matches().get(0).content()).contains("尚未实现订单取消");
    }

    @Test
    void shouldReturnGroundedPaymentEvidenceWithSourceMetadata() {
        KnowledgeSearchResponse result = service.search("Agent能不能直接替我付款", 2);

        assertThat(result.grounded()).isTrue();
        assertThat(result.matches())
                .anySatisfy(match -> {
                    assertThat(match.source()).isEqualTo("payment-policy.md");
                    assertThat(match.section()).isEqualTo("Agent 权限");
                });
    }

    @Test
    void shouldRejectUnrelatedQuestionWhenNoEvidencePassesThreshold() {
        KnowledgeSearchResponse result = service.search("火星殖民地的天气如何", 3);

        assertThat(result.grounded()).isFalse();
        assertThat(result.matches()).isEmpty();
    }

    @Test
    void shouldReturnGroundedKeyboardSelectionGuidance() {
        KnowledgeSearchResponse result = service.search("办公静音键盘应该怎么选布局和连接方式", 3);

        assertThat(result.grounded()).isTrue();
        assertThat(result.matches())
                .anySatisfy(match -> assertThat(match.source()).isEqualTo("keyboard-buying-guide.md"));
    }
}
