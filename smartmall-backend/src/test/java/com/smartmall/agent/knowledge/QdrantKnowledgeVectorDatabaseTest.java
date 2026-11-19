package com.smartmall.agent.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.agent.config.AgentQdrantProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class QdrantKnowledgeVectorDatabaseTest {

    @Test
    void shouldReadManifestAndQueryKnowledgePayload() {
        AgentQdrantProperties properties = new AgentQdrantProperties();
        properties.setBaseUrl("http://qdrant.test:6333");
        properties.setCollectionName("smartmall_knowledge_v1");
        RestClient.Builder builder = RestClient.builder().baseUrl(properties.getBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        QdrantKnowledgeVectorDatabase database = new QdrantKnowledgeVectorDatabase(
                properties, builder.build(), new ObjectMapper());

        server.expect(once(), requestTo("http://qdrant.test:6333/collections/smartmall_knowledge_v1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"result":{"config":{"params":{"vectors":{"size":1024}}}}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(
                        "http://qdrant.test:6333/collections/smartmall_knowledge_v1/points/scroll"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"result":{"points":[{"id":"11111111-1111-1111-1111-111111111111","payload":{
                          "indexHash":"hash-1","embeddingModel":"BAAI/bge-m3"
                        }}],"next_page_offset":null}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(
                        "http://qdrant.test:6333/collections/smartmall_knowledge_v1/points/query"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"query":[0.1,0.2],"limit":3,"score_threshold":0.4,
                         "with_payload":true,"with_vector":false}
                        """))
                .andRespond(withSuccess("""
                        {"result":{"points":[{"id":"11111111-1111-1111-1111-111111111111","score":0.91,"payload":{
                          "title":"支付规则","section":"支付授权","source":"payment.md","content":"用户主动支付"
                        }}]}}
                        """, MediaType.APPLICATION_JSON));

        database.ensureCollection(1024);
        assertThat(database.manifests()).containsEntry(
                "11111111-1111-1111-1111-111111111111",
                new KnowledgePointManifest(
                        "11111111-1111-1111-1111-111111111111", "hash-1", "BAAI/bge-m3"));
        assertThat(database.search(new float[]{0.1f, 0.2f}, 3, 0.4))
                .containsExactly(new KnowledgeVectorSearchResult(
                        "11111111-1111-1111-1111-111111111111",
                        "支付规则", "支付授权", "payment.md", "用户主动支付", 0.91));
        server.verify();
    }
}
