package com.smartmall.agent.knowledge;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeDocumentLoaderTest {

    private final KnowledgeDocumentLoader loader = new KnowledgeDocumentLoader(new DefaultResourceLoader());

    @Test
    void shouldParseFrontMatterAndRemoveItFromMarkdown() {
        KnowledgeDocument document = loader.parse("policy.md", """
                ---
                documentId: order-policy
                version: 2.1
                updatedAt: 2026-10-27
                ---
                # 订单规则

                正文
                """);

        assertThat(document.documentId()).isEqualTo("order-policy");
        assertThat(document.version()).isEqualTo("2.1");
        assertThat(document.updatedAt()).isEqualTo("2026-10-27");
        assertThat(document.markdown()).startsWith("# 订单规则").doesNotContain("documentId:");
    }

    @Test
    void shouldUseSafeMetadataFallbacksWhenFrontMatterIsAbsent() {
        KnowledgeDocument document = loader.parse("shipping-policy.md", "# 配送规则\n\n正文");

        assertThat(document.documentId()).isEqualTo("shipping-policy");
        assertThat(document.version()).isEqualTo("unversioned");
        assertThat(document.updatedAt()).isEmpty();
    }
}
