package com.smartmall.product.dto;

import java.util.List;

public record ProductDetailResponse(
        long id,
        String name,
        String subtitle,
        String description,
        List<SkuResponse> skus
) {
}
