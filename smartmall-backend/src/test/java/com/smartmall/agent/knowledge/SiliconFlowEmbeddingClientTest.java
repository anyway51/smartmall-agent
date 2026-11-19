package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentEmbeddingProperties;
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

class SiliconFlowEmbeddingClientTest {

    @Test
    void shouldCallEmbeddingEndpointAndPreserveInputOrder() {
        AgentEmbeddingProperties properties = new AgentEmbeddingProperties();
        properties.setApiKey("test-key");
        properties.setBaseUrl("https://api.example.test/v1");
        properties.setModel("BAAI/bge-m3");
        properties.setDimensions(3);

        RestClient.Builder builder = RestClient.builder().baseUrl(properties.getBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo("https://api.example.test/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(content().json("""
                        {"model":"BAAI/bge-m3","input":["文档一","文档二"]}
                        """))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            {"index": 1, "embedding": [0.4, 0.5, 0.6]},
                            {"index": 0, "embedding": [0.1, 0.2, 0.3]}
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        SiliconFlowEmbeddingClient client = new SiliconFlowEmbeddingClient(properties, builder.build());
        List<float[]> result = client.embed(List.of("文档一", "文档二"));

        assertThat(result).hasSize(2);
        assertThat(result.get(0)).containsExactly(0.1f, 0.2f, 0.3f);
        assertThat(result.get(1)).containsExactly(0.4f, 0.5f, 0.6f);
        server.verify();
    }
}
