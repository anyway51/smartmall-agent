package com.smartmall.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record OrderItemRequest(
        @NotNull @Min(1) Long skuId,
        @NotNull @Min(1) @Max(99) Integer quantity,
        @DecimalMin(value = "0.01", message = "Expected unit price must be greater than zero")
        BigDecimal expectedUnitPrice) {

    public OrderItemRequest(Long skuId, Integer quantity) {
        this(skuId, quantity, null);
    }
}
