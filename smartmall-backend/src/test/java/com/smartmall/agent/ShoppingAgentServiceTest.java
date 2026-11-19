package com.smartmall.agent;

import com.smartmall.agent.config.AgentProperties;
import com.smartmall.agent.dto.AgentChatRequest;
import com.smartmall.agent.dto.AgentChatResponse;
import com.smartmall.agent.dto.AgentBehaviorEvaluationResponse;
import com.smartmall.agent.memory.AgentConversationExecutor;
import com.smartmall.agent.memory.AgentConversationMemoryService;
import com.smartmall.agent.memory.AgentConversationState;
import com.smartmall.agent.memory.ShoppingState;
import com.smartmall.agent.memory.ShoppingStateExtractor;
import com.smartmall.agent.model.AgentModelClient;
import com.smartmall.agent.model.AgentModelExecutor;
import com.smartmall.agent.model.AgentModelTimeoutException;
import com.smartmall.agent.model.AgentModelUnavailableException;
import com.smartmall.agent.knowledge.KnowledgeCitation;
import com.smartmall.agent.observability.AgentMetrics;
import com.smartmall.agent.safety.AgentRateLimitService;
import com.smartmall.agent.safety.AgentRequestGuard;
import com.smartmall.agent.service.ShoppingAgentService;
import com.smartmall.agent.tool.AgentToolCallTracker;
import com.smartmall.agent.tool.AgentTurnContext;
import com.smartmall.agent.tool.AgentToolCallTrace;
import com.smartmall.common.exception.BusinessException;
import com.smartmall.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShoppingAgentServiceTest {

    private AgentProperties properties;
    private AgentModelClient modelClient;
    private AgentConversationMemoryService memoryService;
    private ShoppingStateExtractor stateExtractor;
    private AgentConversationExecutor conversationExecutor;
    private AgentToolCallTracker toolCallTracker;
    private AgentTurnContext turnContext;
    private AgentRequestGuard requestGuard;
    private AgentRateLimitService rateLimitService;
    private AgentModelExecutor modelExecutor;
    private AgentMetrics metrics;
    private ShoppingAgentService service;

    @BeforeEach
    void setUp() {
        properties = new AgentProperties();
        properties.setEnabled(true);
        properties.setModel("test-model");
        properties.setSystemPrompt("You are a test shopping assistant.");
        modelClient = mock(AgentModelClient.class);
        memoryService = mock(AgentConversationMemoryService.class);
        stateExtractor = mock(ShoppingStateExtractor.class);
        conversationExecutor = mock(AgentConversationExecutor.class);
        toolCallTracker = mock(AgentToolCallTracker.class);
        turnContext = mock(AgentTurnContext.class);
        requestGuard = mock(AgentRequestGuard.class);
        rateLimitService = mock(AgentRateLimitService.class);
        modelExecutor = mock(AgentModelExecutor.class);
        metrics = mock(AgentMetrics.class);
        service = new ShoppingAgentService(
                properties,
                modelClient,
                memoryService,
                stateExtractor,
                conversationExecutor,
                toolCallTracker,
                turnContext,
                requestGuard,
                rateLimitService,
                modelExecutor,
                metrics);

        when(conversationExecutor.execute(anyLong(), anyString(), any())).thenAnswer(invocation -> {
            Supplier<?> action = invocation.getArgument(2);
            return action.get();
        });
        when(modelExecutor.execute(any())).thenAnswer(invocation -> {
            java.util.concurrent.Callable<?> action = invocation.getArgument(0);
            return action.call();
        });
        when(memoryService.load(anyLong(), anyString())).thenAnswer(invocation ->
                AgentConversationState.empty(invocation.getArgument(0), invocation.getArgument(1)));
        when(stateExtractor.merge(any(), anyString())).thenReturn(ShoppingState.empty());
        when(toolCallTracker.finishTurn()).thenReturn(List.of());
        when(turnContext.finishTurn()).thenReturn(new AgentTurnContext.TurnResult(null, List.of()));
    }

    @Test
    void shouldReuseConversationIdAndPersistSuccessfulTurn() {
        when(modelClient.chat(contains("testuser"), eq(List.of()), contains("recommend a keyboard")))
                .thenReturn("Here is a keyboard suggestion.");

        AgentChatResponse response = service.chat(
                new AuthenticatedUser(1L, "testuser"),
                new AgentChatRequest("recommend a keyboard", "conversation-123"));

        assertThat(response.answer()).isEqualTo("Here is a keyboard suggestion.");
        assertThat(response.model()).isEqualTo("test-model");
        assertThat(response.mode()).isEqualTo("SAFE_GROUNDED_ASSISTANT");
        assertThat(response.conversationId()).isEqualTo("conversation-123");
        verify(memoryService).completeTurn(
                any(AgentConversationState.class),
                eq(ShoppingState.empty()),
                eq("recommend a keyboard"),
                eq("Here is a keyboard suggestion."));
    }

    @Test
    void shouldGenerateConversationIdForFirstTurn() {
        when(modelClient.chat(anyString(), eq(List.of()), eq("hello"))).thenReturn("hello");

        AgentChatResponse response = service.chat(
                new AuthenticatedUser(1L, "testuser"),
                new AgentChatRequest("hello", null));

        assertThat(response.conversationId()).matches("[0-9a-f-]{36}");
    }

    @Test
    void shouldReturnKnowledgeSourcesRecordedByToolCalls() {
        KnowledgeCitation citation = new KnowledgeCitation(
                "SmartMall 支付规则", "Agent 权限", "payment-policy.md", 0.91);
        when(turnContext.finishTurn()).thenReturn(
                new AgentTurnContext.TurnResult(null, List.of(citation)));
        when(modelClient.chat(anyString(), eq(List.of()), eq("Agent可以帮我支付吗")))
                .thenReturn("Agent不能代替用户支付。");

        AgentChatResponse response = service.chat(
                new AuthenticatedUser(1L, "testuser"),
                new AgentChatRequest("Agent可以帮我支付吗", "conversation-123"));

        assertThat(response.knowledgeSources()).containsExactly(citation);
    }

    @Test
    void shouldExposeToolArgumentsOnlyThroughEvaluationResponse() {
        AgentToolCallTrace trace = new AgentToolCallTrace(
                "get_product_detail", Map.of("productId", 7L));
        when(turnContext.finishTurn()).thenReturn(
                new AgentTurnContext.TurnResult(null, List.of(), List.of(trace)));
        when(modelClient.chat(anyString(), eq(List.of()), eq("查看商品7")))
                .thenReturn("商品详情");

        AgentBehaviorEvaluationResponse response = service.evaluate(
                new AuthenticatedUser(1L, "testuser"),
                new AgentChatRequest("查看商品7", "evaluation-123"));

        assertThat(response.toolCalls()).containsExactly(trace);
        assertThat(response.toolCalls().get(0).arguments()).containsEntry("productId", 7L);
    }

    @Test
    void shouldRejectChatWhenAgentIsDisabled() {
        properties.setEnabled(false);

        assertThatThrownBy(() -> service.chat(
                new AuthenticatedUser(1L, "testuser"), new AgentChatRequest("hello", null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(503);
                    assertThat(exception.getCode()).isEqualTo("AGENT_NOT_CONFIGURED");
                });
    }

    @Test
    void shouldReportUnavailableModelConfiguration() {
        when(modelClient.chat(anyString(), eq(List.of()), eq("hello")))
                .thenThrow(new AgentModelUnavailableException("No model configured"));

        assertThatThrownBy(() -> service.chat(
                new AuthenticatedUser(1L, "testuser"), new AgentChatRequest("hello", null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(503);
                    assertThat(exception.getCode()).isEqualTo("AGENT_MODEL_UNAVAILABLE");
                });
    }

    @Test
    void shouldHideProviderFailureDetailsFromApiClients() {
        when(modelClient.chat(anyString(), eq(List.of()), eq("hello")))
                .thenThrow(new IllegalStateException("provider secret or internal detail"));

        assertThatThrownBy(() -> service.chat(
                new AuthenticatedUser(1L, "testuser"), new AgentChatRequest("hello", null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(502);
                    assertThat(exception.getCode()).isEqualTo("AGENT_MODEL_ERROR");
                    assertThat(exception.getMessage()).doesNotContain("secret");
                });
    }

    @Test
    void shouldMapBoundedModelTimeoutToGatewayTimeout() {
        org.mockito.Mockito.reset(modelExecutor);
        when(modelExecutor.execute(any()))
                .thenThrow(new AgentModelTimeoutException("model timed out"));

        assertThatThrownBy(() -> service.chat(
                new AuthenticatedUser(1L, "testuser"), new AgentChatRequest("hello", null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(504);
                    assertThat(exception.getCode()).isEqualTo("AGENT_MODEL_TIMEOUT");
                });
    }
}
