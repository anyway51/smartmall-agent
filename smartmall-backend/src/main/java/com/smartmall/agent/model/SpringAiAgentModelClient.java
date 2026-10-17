package com.smartmall.agent.model;

import com.smartmall.agent.tool.ShoppingAgentTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class SpringAiAgentModelClient implements AgentModelClient {

    private final ObjectProvider<ChatClient.Builder> chatClientBuilders;
    private final ShoppingAgentTools shoppingAgentTools;

    public SpringAiAgentModelClient(
            ObjectProvider<ChatClient.Builder> chatClientBuilders,
            ShoppingAgentTools shoppingAgentTools) {
        this.chatClientBuilders = chatClientBuilders;
        this.shoppingAgentTools = shoppingAgentTools;
    }

    @Override
    public String chat(String systemPrompt, String userMessage) {
        ChatClient.Builder builder = chatClientBuilders.getIfAvailable();
        if (builder == null) {
            throw new AgentModelUnavailableException(
                    "No Spring AI chat model is configured. Enable a chat provider and configure its API key.");
        }

        String answer = builder.build()
                .prompt()
                .system(systemPrompt)
                .user(userMessage)
                .tools(shoppingAgentTools)
                .call()
                .content();
        if (!StringUtils.hasText(answer)) {
            throw new AgentModelUnavailableException("The configured chat model returned an empty response.");
        }
        return answer;
    }
}
