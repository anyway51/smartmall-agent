package com.smartmall.agent.memory;

import java.math.BigDecimal;
import java.util.List;

public record ShoppingState(
        String category,
        BigDecimal maxBudget,
        String useCase,
        List<String> preferences,
        List<Long> candidateSkuIds) {

    public static ShoppingState empty() {
        return new ShoppingState(null, null, null, List.of(), List.of());
    }

    public ShoppingState withCandidateSkuIds(List<Long> skuIds) {
        return new ShoppingState(category, maxBudget, useCase, preferences, List.copyOf(skuIds));
    }
}
