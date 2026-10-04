package com.smartmall.order.dto;

public record OrderCreationResult(OrderResponse order, boolean replayed) {
}
