package com.smartmall.agent.tool;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AgentTurnContext {

    private final ThreadLocal<Turn> currentTurn = new ThreadLocal<>();

    public void begin(long userId, String conversationId) {
        currentTurn.set(new Turn(userId, conversationId, null));
    }

    public Identity requireIdentity() {
        Turn turn = currentTurn.get();
        if (turn == null) {
            throw new IllegalStateException("Agent tool was invoked outside an authenticated Agent turn");
        }
        return new Identity(turn.userId, turn.conversationId);
    }

    public void recordDraft(AgentOrderDraftResponse draft) {
        Turn turn = currentTurn.get();
        if (turn == null) {
            throw new IllegalStateException("Agent order draft was prepared outside an Agent turn");
        }
        currentTurn.set(new Turn(turn.userId, turn.conversationId, draft));
    }

    public Optional<AgentOrderDraftResponse> finish() {
        Turn turn = currentTurn.get();
        currentTurn.remove();
        return turn == null ? Optional.empty() : Optional.ofNullable(turn.draft);
    }

    public record Identity(long userId, String conversationId) {
    }

    private record Turn(long userId, String conversationId, AgentOrderDraftResponse draft) {
    }
}
