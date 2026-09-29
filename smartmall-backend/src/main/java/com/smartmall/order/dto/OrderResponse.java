package com.smartmall.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(long id, String orderNo, String status, BigDecimal totalAmount,
                            LocalDateTime createdAt, List<OrderItemResponse> items) {
}
