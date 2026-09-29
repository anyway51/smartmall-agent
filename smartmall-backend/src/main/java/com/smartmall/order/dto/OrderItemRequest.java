package com.smartmall.order.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record OrderItemRequest(
        @NotNull @Min(1) Long skuId,
        @NotNull @Min(1) @Max(99) Integer quantity) {
}
