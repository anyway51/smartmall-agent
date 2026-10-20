package com.smartmall.agent.observability;

import com.smartmall.agent.tool.AgentTurnContext;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class AgentMetrics {

    private final MeterRegistry registry;

    public AgentMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordRequest(String outcome, Duration duration) {
        Counter.builder("smartmall.agent.requests")
                .description("SmartMall Agent requests by outcome")
                .tag("outcome", outcome)
                .register(registry)
                .increment();
        Timer.builder("smartmall.agent.request.duration")
                .description("SmartMall Agent request duration")
                .tag("outcome", outcome)
                .register(registry)
                .record(duration);
    }

    public void recordTurn(AgentTurnContext.TurnResult result) {
        result.toolNames().stream().distinct().forEach(toolName ->
                Counter.builder("smartmall.agent.tool.calls")
                        .description("SmartMall Agent tool calls")
                        .tag("tool", toolName)
                        .register(registry)
                        .increment(result.toolNames().stream().filter(toolName::equals).count()));
        if (!result.knowledgeSources().isEmpty()) {
            registry.counter("smartmall.agent.rag.grounded").increment();
        }
        if (result.orderDraft() != null) {
            registry.counter("smartmall.agent.drafts.prepared").increment();
        }
    }

    public void recordRateLimitDegraded() {
        registry.counter("smartmall.agent.rate_limit.degraded").increment();
    }
}
