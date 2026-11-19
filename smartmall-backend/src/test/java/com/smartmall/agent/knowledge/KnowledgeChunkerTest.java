package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeChunkerTest {

    private AgentKnowledgeProperties properties;
    private KnowledgeChunker chunker;

    @BeforeEach
    void setUp() {
        properties = new AgentKnowledgeProperties();
        properties.setTargetChunkCharacters(240);
        properties.setMaxChunkCharacters(320);
        properties.setOverlapCharacters(60);
        properties.setMaxChunkTokens(300);
        chunker = new KnowledgeChunker(properties, new ApproximateKnowledgeTokenCounter());
    }

    @Test
    void shouldPreserveMarkdownHeadingHierarchy() {
        KnowledgeDocument document = document("""
                # 键盘指南

                ## 办公选择

                办公环境关注噪音和舒适度。

                ### 连接方式

                有线连接稳定，无线连接更整洁。
                """);

        List<KnowledgeChunkDraft> chunks = chunker.chunk(document);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).title()).isEqualTo("键盘指南");
        assertThat(chunks.get(0).sectionPath()).containsExactly("办公选择");
        assertThat(chunks.get(1).sectionPath()).containsExactly("办公选择", "连接方式");
        assertThat(chunks.get(1).section()).isEqualTo("连接方式");
    }

    @Test
    void shouldSplitLongSectionAtSentenceBoundariesAndKeepBoundedOverlap() {
        String paragraph = "第一条规则用于解释订单创建条件。".repeat(12)
                + "第二条规则用于解释价格变化后的重新确认。".repeat(12);
        KnowledgeDocument document = document("# 订单规则\n\n## 创建订单\n\n" + paragraph);

        List<KnowledgeChunkDraft> chunks = chunker.chunk(document);

        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> {
            assertThat(chunk.content().length()).isLessThanOrEqualTo(320);
            assertThat(new ApproximateKnowledgeTokenCounter().count(chunk.content())).isLessThanOrEqualTo(300);
            assertThat(chunk.section()).isEqualTo("创建订单");
        });
        assertThat(chunks.get(1).content()).contains("规则");
    }

    @Test
    void shouldNeverCarryOverlapAcrossDifferentSections() {
        String first = "第一章节专属标记。".repeat(35);
        KnowledgeDocument document = document("""
                # 测试文档

                ## 第一章节

                %s

                ## 第二章节

                第二章节独立内容。
                """.formatted(first));

        List<KnowledgeChunkDraft> chunks = chunker.chunk(document);
        KnowledgeChunkDraft secondSection = chunks.stream()
                .filter(chunk -> chunk.section().equals("第二章节"))
                .findFirst()
                .orElseThrow();

        assertThat(secondSection.content()).isEqualTo("第二章节独立内容。");
        assertThat(secondSection.content()).doesNotContain("第一章节专属标记");
    }

    private KnowledgeDocument document(String markdown) {
        return new KnowledgeDocument("test-document", "test.md", "1.0", "2026-10-27", markdown);
    }
}
