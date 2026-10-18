package com.smartmall.agent.tool;

import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class AgentToolCallTracker {

    private final ThreadLocal<Set<Long>> candidateSkuIds = new ThreadLocal<>();

    public void beginTurn() {
        candidateSkuIds.set(new LinkedHashSet<>());
    }

    public void recordSku(long skuId) {
        Set<Long> current = candidateSkuIds.get();
        if (current != null && skuId > 0) {
            current.add(skuId);
        }
    }

    public void recordSkus(List<Long> skuIds) {
        if (skuIds != null) {
            skuIds.forEach(id -> {
                if (id != null) {
                    recordSku(id);
                }
            });
        }
    }

    public List<Long> finishTurn() {
        Set<Long> current = candidateSkuIds.get();
        candidateSkuIds.remove();
        return current == null ? List.of() : current.stream().limit(10).toList();
    }
}
