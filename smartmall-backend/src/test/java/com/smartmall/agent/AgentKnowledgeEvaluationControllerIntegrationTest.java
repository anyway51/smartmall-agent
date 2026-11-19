package com.smartmall.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "smartmall.agent.evaluation.enabled=true",
        "smartmall.agent.knowledge.enabled=true",
        "smartmall.agent.knowledge.provider=local"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AgentKnowledgeEvaluationControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void shouldRequireAuthenticationForEvaluationEndpoint() throws Exception {
        mockMvc.perform(post("/api/v1/agent/evaluations/knowledge-search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"商品和SKU有什么区别","strategy":"DENSE","limit":3}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnStructuredKnowledgeEvaluationResult() throws Exception {
        String token = registerAndGetToken();

        mockMvc.perform(post("/api/v1/agent/evaluations/knowledge-search")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"商品和SKU有什么区别","strategy":"DENSE","limit":3}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.strategy").value("DENSE"))
                .andExpect(jsonPath("$.data.grounded").value(true))
                .andExpect(jsonPath("$.data.matches[0].source").value("catalog-sku-guide.md"));
    }

    @Test
    void shouldExposeOnlyNonSecretEvaluationConfiguration() throws Exception {
        String token = registerAndGetToken();

        mockMvc.perform(get("/api/v1/agent/evaluations/configuration")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.knowledgeEnabled").value(true))
                .andExpect(jsonPath("$.data.knowledgeProvider").value("local"))
                .andExpect(jsonPath("$.data.topK").value(3))
                .andExpect(jsonPath("$.data.agentModel").isString())
                .andExpect(jsonPath("$.data.apiKey").doesNotExist());
    }

    @Test
    void shouldRequireAuthenticationForBehaviorTrace() throws Exception {
        mockMvc.perform(post("/api/v1/agent/evaluations/behavior-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"查看商品7","conversationId":"evaluation-test"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    private String registerAndGetToken() throws Exception {
        String username = "rageval" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", "Password123",
                                "displayName", "RAG Evaluator"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode data = objectMapper.readTree(response).path("data");
        return data.path("accessToken").asText();
    }
}
