package com.smartmall.agent.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AgentOrderDraftResponse(
        String draftId,
        String conversationId,
        long productId,
        long skuId,
        String productName,
        String skuName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal totalAmount,
        int availableQuantity,
        String status,
        int version,
        Instant expiresAt,
        Long orderId) {
}
