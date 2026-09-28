package com.smartmall.product.dto;

import java.math.BigDecimal;

public record SkuResponse(
        long id,
        String skuCode,
        String name,
        BigDecimal price
) {
}
