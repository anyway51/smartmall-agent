package com.smartmall.product.cache;

import com.smartmall.product.dto.ProductDetailResponse;

public record ProductCacheLookup(Status status, ProductDetailResponse product) {

    public enum Status {
        HIT,
        NEGATIVE_HIT,
        MISS
    }

    public static ProductCacheLookup hit(ProductDetailResponse product) {
        return new ProductCacheLookup(Status.HIT, product);
    }

    public static ProductCacheLookup negativeHit() {
        return new ProductCacheLookup(Status.NEGATIVE_HIT, null);
    }

    public static ProductCacheLookup miss() {
        return new ProductCacheLookup(Status.MISS, null);
    }
}
