package com.smartmall.agent;

import com.smartmall.agent.model.AgentModelUnavailableException;
import com.smartmall.agent.model.SpringAiAgentModelClient;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SpringAiAgentModelClientTest {

    @Test
    void shouldUseSpringAiChatClientForModelCall() {
        ChatModel stubModel = prompt -> new ChatResponse(List.of(
                new Generation(new AssistantMessage("stub model answer"))));
        ObjectProvider<ChatClient.Builder> builders = mockProvider();
        when(builders.getIfAvailable()).thenReturn(ChatClient.builder(stubModel));

        SpringAiAgentModelClient client = new SpringAiAgentModelClient(builders);

        assertThat(client.chat("system instruction", "hello"))
                .isEqualTo("stub model answer");
    }

    @Test
    void shouldFailClearlyWhenNoChatModelBeanExists() {
        ObjectProvider<ChatClient.Builder> builders = mockProvider();
        when(builders.getIfAvailable()).thenReturn(null);

        SpringAiAgentModelClient client = new SpringAiAgentModelClient(builders);

        assertThatThrownBy(() -> client.chat("system instruction", "hello"))
                .isInstanceOf(AgentModelUnavailableException.class)
                .hasMessageContaining("No Spring AI chat model");
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<ChatClient.Builder> mockProvider() {
        return mock(ObjectProvider.class);
    }
}
