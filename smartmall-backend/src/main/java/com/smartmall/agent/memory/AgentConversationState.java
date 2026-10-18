package com.smartmall.agent.memory;

import java.time.Instant;
import java.util.List;

public record AgentConversationState(
        long userId,
        String conversationId,
        ShoppingState shoppingState,
        List<AgentMessage> recentMessages,
        long revision,
        Instant updatedAt) {

    public static AgentConversationState empty(long userId, String conversationId) {
        return new AgentConversationState(
                userId,
                conversationId,
                ShoppingState.empty(),
                List.of(),
                0,
                Instant.now());
    }
}
