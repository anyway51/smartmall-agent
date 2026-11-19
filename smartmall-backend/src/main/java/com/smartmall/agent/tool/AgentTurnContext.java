package com.smartmall.agent.tool;

import com.smartmall.agent.config.AgentRuntimeProperties;
import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.knowledge.KnowledgeCitation;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class AgentTurnContext {

    private final ThreadLocal<Turn> currentTurn = new ThreadLocal<>();
    private final AgentRuntimeProperties properties;

    public AgentTurnContext(AgentRuntimeProperties properties) {
        this.properties = properties;
    }

    public void begin(long userId, String conversationId) {
        currentTurn.set(new Turn(userId, conversationId, null, List.of(), List.of()));
    }

    public void beforeToolCall(String toolName) {
        beforeToolCall(toolName, Map.of());
    }

    public void beforeToolCall(String toolName, Map<String, Object> arguments) {
        Turn turn = requireTurn();
        if (turn.toolCalls.size() >= properties.getMaxToolCalls()) {
            throw new AgentToolCallLimitExceededException(properties.getMaxToolCalls());
        }
        List<AgentToolCallTrace> toolCalls = new ArrayList<>(turn.toolCalls);
        toolCalls.add(new AgentToolCallTrace(toolName, arguments));
        currentTurn.set(new Turn(
                turn.userId, turn.conversationId, turn.draft, turn.knowledgeSources, List.copyOf(toolCalls)));
    }

    public Identity requireIdentity() {
        Turn turn = requireTurn();
        return new Identity(turn.userId, turn.conversationId);
    }

    public void recordDraft(AgentOrderDraftResponse draft) {
        Turn turn = currentTurn.get();
        if (turn == null) {
            throw new IllegalStateException("Agent order draft was prepared outside an Agent turn");
        }
        currentTurn.set(new Turn(turn.userId, turn.conversationId, draft, turn.knowledgeSources, turn.toolCalls));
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
        currentTurn.set(new Turn(turn.userId, turn.conversationId, turn.draft, List.copyOf(combined), turn.toolCalls));
    }

    public Optional<AgentOrderDraftResponse> finish() {
        return Optional.ofNullable(finishTurn().orderDraft());
    }

    public TurnResult finishTurn() {
        Turn turn = currentTurn.get();
        currentTurn.remove();
        return turn == null
                ? new TurnResult(null, List.of(), List.of())
                : new TurnResult(turn.draft, turn.knowledgeSources, turn.toolCalls);
    }

    private Turn requireTurn() {
        Turn turn = currentTurn.get();
        if (turn == null) {
            throw new IllegalStateException("Agent tool was invoked outside an authenticated Agent turn");
        }
        return turn;
    }

    public record Identity(long userId, String conversationId) {
    }

    public record TurnResult(
            AgentOrderDraftResponse orderDraft,
            List<KnowledgeCitation> knowledgeSources,
            List<AgentToolCallTrace> toolCalls) {

        public TurnResult(AgentOrderDraftResponse orderDraft, List<KnowledgeCitation> knowledgeSources) {
            this(orderDraft, knowledgeSources, List.of());
        }

        public List<String> toolNames() {
            return toolCalls.stream().map(AgentToolCallTrace::name).toList();
        }
    }

    private record Turn(
            long userId,
            String conversationId,
            AgentOrderDraftResponse draft,
            List<KnowledgeCitation> knowledgeSources,
            List<AgentToolCallTrace> toolCalls) {
    }
}
