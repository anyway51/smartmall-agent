package com.smartmall.order.dto;

import java.math.BigDecimal;

public record OrderItemResponse(long skuId, long productId, String productName, String skuName,
                                BigDecimal unitPrice, int quantity, BigDecimal lineAmount) {
}
