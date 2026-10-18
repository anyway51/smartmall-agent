package com.smartmall.product.recommendation;

import java.math.BigDecimal;

public record RecommendationCriteria(
        String category,
        BigDecimal maxBudget,
        String useCase,
        String preferences
) {
}
