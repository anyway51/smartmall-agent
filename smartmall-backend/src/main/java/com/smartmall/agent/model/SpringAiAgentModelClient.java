package com.smartmall.agent.model;

import com.smartmall.agent.memory.AgentMessage;
import com.smartmall.agent.tool.ShoppingAgentTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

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
    public String chat(String systemPrompt, List<AgentMessage> history, String userMessage) {
        ChatClient.Builder builder = chatClientBuilders.getIfAvailable();
        if (builder == null) {
            throw new AgentModelUnavailableException(
                    "No Spring AI chat model is configured. Enable a chat provider and configure its API key.");
        }

        List<Message> historyMessages = history.stream()
                .map(message -> message.role() == AgentMessage.Role.USER
                        ? new UserMessage(message.content())
                        : new AssistantMessage(message.content()))
                .map(Message.class::cast)
                .toList();

        String answer = builder.build().prompt()
                .system(systemPrompt)
                .messages(historyMessages)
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
