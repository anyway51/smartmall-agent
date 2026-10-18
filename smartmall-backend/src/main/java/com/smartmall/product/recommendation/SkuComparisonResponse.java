package com.smartmall.product.recommendation;

import java.math.BigDecimal;

public record SkuComparisonResponse(
        long productId,
        String productName,
        long skuId,
        String skuCode,
        String skuName,
        BigDecimal price,
        int availableQuantity,
        String category,
        String brand,
        String useCases,
        String tags,
        String color,
        String connectionType,
        String switchType,
        String noiseLevel
) {
}
