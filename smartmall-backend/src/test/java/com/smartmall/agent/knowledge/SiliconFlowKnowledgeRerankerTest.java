package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentEmbeddingProperties;
import com.smartmall.agent.config.AgentRerankProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SiliconFlowKnowledgeRerankerTest {

    @Test
    void shouldReuseEmbeddingKeyAndMapRerankerScores() {
        AgentEmbeddingProperties embeddingProperties = new AgentEmbeddingProperties();
        embeddingProperties.setApiKey("shared-test-key");
        AgentRerankProperties rerankProperties = new AgentRerankProperties();
        rerankProperties.setModel("BAAI/bge-reranker-v2-m3");

        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.example.test/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo("https://api.example.test/v1/rerank"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer shared-test-key"))
                .andExpect(content().json("""
                        {"model":"BAAI/bge-reranker-v2-m3","query":"待支付订单会取消吗",\
                        "documents":["订单创建规则","待支付订单不会自动取消"],\
                        "top_n":2,"return_documents":false}
                        """))
                .andRespond(withSuccess("""
                        {"id":"rerank-test","results":[
                          {"index":1,"relevance_score":0.96},
                          {"index":0,"relevance_score":0.41}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        SiliconFlowKnowledgeReranker reranker = new SiliconFlowKnowledgeReranker(
                rerankProperties, embeddingProperties, builder.build());
        List<KnowledgeRerankResult> results = reranker.rerank(
                "待支付订单会取消吗",
                List.of(
                        new KnowledgeRerankDocument("1", "订单创建规则"),
                        new KnowledgeRerankDocument("2", "待支付订单不会自动取消")),
                2);

        assertThat(results).containsExactly(
                new KnowledgeRerankResult(1, 0.96),
                new KnowledgeRerankResult(0, 0.41));
        server.verify();
    }
}
