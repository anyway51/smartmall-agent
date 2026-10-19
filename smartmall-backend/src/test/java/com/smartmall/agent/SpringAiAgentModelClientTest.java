package com.smartmall.agent;

import com.smartmall.agent.memory.AgentMessage;
import com.smartmall.agent.model.AgentModelUnavailableException;
import com.smartmall.agent.model.SpringAiAgentModelClient;
import com.smartmall.agent.tool.ShoppingAgentTools;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SpringAiAgentModelClientTest {

    @Test
    void shouldUseSpringAiChatClientForModelCall() {
        AtomicReference<Prompt> capturedPrompt = new AtomicReference<>();
        ChatModel stubModel = prompt -> {
            capturedPrompt.set(prompt);
            return new ChatResponse(List.of(
                    new Generation(new AssistantMessage("stub model answer"))));
        };
        ObjectProvider<ChatClient.Builder> builders = mockProvider();
        when(builders.getIfAvailable()).thenReturn(ChatClient.builder(stubModel));
        ShoppingAgentTools tools = mock(ShoppingAgentTools.class);

        SpringAiAgentModelClient client = new SpringAiAgentModelClient(builders, tools);

        assertThat(client.chat(
                "system instruction",
                List.of(
                        new AgentMessage(AgentMessage.Role.USER, "earlier question"),
                        new AgentMessage(AgentMessage.Role.ASSISTANT, "earlier answer")),
                "hello"))
                .isEqualTo("stub model answer");
        assertThat(capturedPrompt.get().getInstructions()).hasSize(4);
        assertThat(capturedPrompt.get().getOptions()).isInstanceOf(ToolCallingChatOptions.class);
        ToolCallingChatOptions options = (ToolCallingChatOptions) capturedPrompt.get().getOptions();
        assertThat(options.getToolCallbacks())
                .extracting(callback -> callback.getToolDefinition().name())
                .containsExactlyInAnyOrder(
                        "search_products",
                        "get_product_detail",
                        "get_inventory",
                        "recommend_products",
                        "compare_skus",
                "find_sku_alternatives",
                "list_my_orders",
                "get_my_order",
                "prepare_order_draft",
                "recommend_for_me",
                "explain_my_order_status",
                        "prepare_repurchase_draft",
                        "search_store_knowledge");
    }

    @Test
    void shouldFailClearlyWhenNoChatModelBeanExists() {
        ObjectProvider<ChatClient.Builder> builders = mockProvider();
        when(builders.getIfAvailable()).thenReturn(null);

        SpringAiAgentModelClient client = new SpringAiAgentModelClient(
                builders,
                mock(ShoppingAgentTools.class));

        assertThatThrownBy(() -> client.chat("system instruction", List.of(), "hello"))
                .isInstanceOf(AgentModelUnavailableException.class)
                .hasMessageContaining("No Spring AI chat model");
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<ChatClient.Builder> mockProvider() {
        return mock(ObjectProvider.class);
    }
}
