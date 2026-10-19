package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LocalKnowledgeEmbeddingServiceTest {

    @Test
    void shouldPlaceRelatedChinesePolicyTextCloserTogether() {
        LocalKnowledgeEmbeddingService service = embeddingService();

        double related = service.cosine(
                service.embed("未支付订单可以取消吗"),
                service.embed("订单取消与超时关单规则"));
        double unrelated = service.cosine(
                service.embed("未支付订单可以取消吗"),
                service.embed("账户密码和登录安全"));

        assertThat(related).isGreaterThan(unrelated);
        assertThat(related).isGreaterThan(0.2);
    }

    @Test
    void shouldRecognizeDomainSynonyms() {
        LocalKnowledgeEmbeddingService service = embeddingService();

        double score = service.cosine(
                service.embed("退钱什么时候到账"),
                service.embed("退款状态和售后规则"));

        assertThat(score).isGreaterThan(0.2);
    }

    private LocalKnowledgeEmbeddingService embeddingService() {
        AgentKnowledgeProperties properties = new AgentKnowledgeProperties();
        properties.setDimensions(1024);
        return new LocalKnowledgeEmbeddingService(properties);
    }
}
