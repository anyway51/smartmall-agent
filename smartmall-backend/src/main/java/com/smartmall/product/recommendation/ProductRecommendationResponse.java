package com.smartmall.product.recommendation;

import java.math.BigDecimal;
import java.util.List;

public record ProductRecommendationResponse(
        long productId,
        String productName,
        long skuId,
        String skuCode,
        String skuName,
        BigDecimal price,
        int availableQuantity,
        String category,
        String brand,
        String color,
        String connectionType,
        String switchType,
        String noiseLevel,
        int score,
        List<String> reasons
) {
}
