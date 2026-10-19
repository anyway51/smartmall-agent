package com.smartmall.agent.tool;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.knowledge.KnowledgeCitation;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class AgentTurnContext {

    private final ThreadLocal<Turn> currentTurn = new ThreadLocal<>();

    public void begin(long userId, String conversationId) {
        currentTurn.set(new Turn(userId, conversationId, null, List.of()));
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
        currentTurn.set(new Turn(turn.userId, turn.conversationId, draft, turn.knowledgeSources));
    }

    public void recordKnowledgeSources(List<KnowledgeCitation> sources) {
        Turn turn = currentTurn.get();
        if (turn == null) {
            throw new IllegalStateException("Agent knowledge was retrieved outside an Agent turn");
        }
        List<KnowledgeCitation> combined = new ArrayList<>(turn.knowledgeSources);
        for (KnowledgeCitation source : sources) {
            boolean duplicate = combined.stream().anyMatch(existing ->
                    existing.source().equals(source.source()) && existing.section().equals(source.section()));
            if (!duplicate) {
                combined.add(source);
            }
        }
        currentTurn.set(new Turn(turn.userId, turn.conversationId, turn.draft, List.copyOf(combined)));
    }

    public Optional<AgentOrderDraftResponse> finish() {
        return Optional.ofNullable(finishTurn().orderDraft());
    }

    public TurnResult finishTurn() {
        Turn turn = currentTurn.get();
        currentTurn.remove();
        return turn == null
                ? new TurnResult(null, List.of())
                : new TurnResult(turn.draft, turn.knowledgeSources);
    }

    public record Identity(long userId, String conversationId) {
    }

    public record TurnResult(
            AgentOrderDraftResponse orderDraft,
            List<KnowledgeCitation> knowledgeSources) {
    }

    private record Turn(
            long userId,
            String conversationId,
            AgentOrderDraftResponse draft,
            List<KnowledgeCitation> knowledgeSources) {
    }
}
