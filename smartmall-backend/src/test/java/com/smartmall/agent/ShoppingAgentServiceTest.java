package com.smartmall.agent;

import com.smartmall.agent.config.AgentProperties;
import com.smartmall.agent.dto.AgentChatResponse;
import com.smartmall.agent.model.AgentModelClient;
import com.smartmall.agent.model.AgentModelUnavailableException;
import com.smartmall.agent.service.ShoppingAgentService;
import com.smartmall.common.exception.BusinessException;
import com.smartmall.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShoppingAgentServiceTest {

    private AgentProperties properties;
    private AgentModelClient modelClient;
    private ShoppingAgentService service;

    @BeforeEach
    void setUp() {
        properties = new AgentProperties();
        properties.setEnabled(true);
        properties.setModel("test-model");
        properties.setSystemPrompt("You are a test shopping assistant.");
        modelClient = mock(AgentModelClient.class);
        service = new ShoppingAgentService(properties, modelClient);
    }

    @Test
    void shouldSendSystemAndUserMessagesToConfiguredModel() {
        when(modelClient.chat(contains("testuser"), contains("recommend a keyboard")))
                .thenReturn("Here is a keyboard suggestion.");

        AgentChatResponse response = service.chat(
                new AuthenticatedUser(1L, "testuser"),
                "recommend a keyboard");

        assertThat(response.answer()).isEqualTo("Here is a keyboard suggestion.");
        assertThat(response.model()).isEqualTo("test-model");
        assertThat(response.mode()).isEqualTo("SHOPPING_RECOMMENDATION");
        verify(modelClient).chat(contains("testuser"), contains("recommend a keyboard"));
    }

    @Test
    void shouldRejectChatWhenAgentIsDisabled() {
        properties.setEnabled(false);

        assertThatThrownBy(() -> service.chat(
                new AuthenticatedUser(1L, "testuser"), "hello"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(503);
                    assertThat(exception.getCode()).isEqualTo("AGENT_NOT_CONFIGURED");
                });
    }

    @Test
    void shouldReportUnavailableModelConfiguration() {
        when(modelClient.chat(contains("testuser"), contains("hello")))
                .thenThrow(new AgentModelUnavailableException("No model configured"));

        assertThatThrownBy(() -> service.chat(
                new AuthenticatedUser(1L, "testuser"), "hello"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(503);
                    assertThat(exception.getCode()).isEqualTo("AGENT_MODEL_UNAVAILABLE");
                });
    }

    @Test
    void shouldHideProviderFailureDetailsFromApiClients() {
        when(modelClient.chat(contains("testuser"), contains("hello")))
                .thenThrow(new IllegalStateException("provider secret or internal detail"));

        assertThatThrownBy(() -> service.chat(
                new AuthenticatedUser(1L, "testuser"), "hello"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(502);
                    assertThat(exception.getCode()).isEqualTo("AGENT_MODEL_ERROR");
                    assertThat(exception.getMessage()).doesNotContain("secret");
                });
    }
}
