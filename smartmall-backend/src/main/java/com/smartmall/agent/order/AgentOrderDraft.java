package com.smartmall.agent.order;

import java.math.BigDecimal;
import java.time.Instant;

public record AgentOrderDraft(
        String draftId,
        long userId,
        String conversationId,
        long productId,
        long skuId,
        String productName,
        String skuName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal totalAmount,
        int availableQuantity,
        AgentOrderDraftStatus status,
        int version,
        String idempotencyKey,
        Long orderId,
        Instant createdAt,
        Instant updatedAt,
        Instant expiresAt) {

    public AgentOrderDraft processing(Instant now) {
        return new AgentOrderDraft(
                draftId, userId, conversationId, productId, skuId, productName, skuName,
                quantity, unitPrice, totalAmount, availableQuantity,
                AgentOrderDraftStatus.PROCESSING, version, idempotencyKey, orderId,
                createdAt, now, expiresAt);
    }

    public AgentOrderDraft waiting(Instant now) {
        return new AgentOrderDraft(
                draftId, userId, conversationId, productId, skuId, productName, skuName,
                quantity, unitPrice, totalAmount, availableQuantity,
                AgentOrderDraftStatus.WAITING_CONFIRMATION, version, idempotencyKey, orderId,
                createdAt, now, expiresAt);
    }

    public AgentOrderDraft refreshed(
            String currentProductName,
            String currentSkuName,
            BigDecimal currentPrice,
            int currentAvailableQuantity,
            int newVersion,
            String newIdempotencyKey,
            Instant now,
            Instant newExpiresAt) {
        return new AgentOrderDraft(
                draftId, userId, conversationId, productId, skuId, currentProductName, currentSkuName,
                quantity, currentPrice, currentPrice.multiply(BigDecimal.valueOf(quantity)), currentAvailableQuantity,
                AgentOrderDraftStatus.WAITING_CONFIRMATION, newVersion, newIdempotencyKey, null,
                createdAt, now, newExpiresAt);
    }

    public AgentOrderDraft executed(long createdOrderId, Instant now) {
        return new AgentOrderDraft(
                draftId, userId, conversationId, productId, skuId, productName, skuName,
                quantity, unitPrice, totalAmount, availableQuantity,
                AgentOrderDraftStatus.EXECUTED, version, idempotencyKey, createdOrderId,
                createdAt, now, expiresAt);
    }
}
