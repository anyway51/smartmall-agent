package com.smartmall.agent.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeKeywordIndexTest {

    @Test
    void shouldRankExactStatusAndSkuTermsAheadOfGenericText() {
        KnowledgeKeywordIndex index = new KnowledgeKeywordIndex();
        KnowledgeChunk exact = chunk(
                "11111111-1111-1111-1111-111111111111",
                "PENDING_PAYMENT 表示订单已经创建但尚未支付，SKU 6 是商品规格标识。");
        KnowledgeChunk generic = chunk(
                "22222222-2222-2222-2222-222222222222",
                "商城订单可以查询商品信息和支付规则。");
        index.synchronize(List.of(generic, exact));

        List<KnowledgeKeywordSearchResult> results = index.search("PENDING_PAYMENT SKU 6", 2);

        assertThat(results).isNotEmpty();
        assertThat(results.get(0).chunk().id()).isEqualTo(exact.id());
        assertThat(results.get(0).score()).isPositive();
    }

    @Test
    void shouldReturnNoResultForTermsMissingFromAllDocuments() {
        KnowledgeKeywordIndex index = new KnowledgeKeywordIndex();
        index.synchronize(List.of(chunk(
                "11111111-1111-1111-1111-111111111111", "订单支付与库存规则")));

        assertThat(index.search("mars_colony", 3)).isEmpty();
    }

    private KnowledgeChunk chunk(String id, String content) {
        return new KnowledgeChunk(
                id, "doc", "订单状态", "待支付", "订单状态 / 待支付", 0,
                "order.md", "1.0", "2026-10-27", content, KnowledgeHashing.sha256(content));
    }
}
