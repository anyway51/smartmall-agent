package com.smartmall.agent.personalization;

import com.smartmall.agent.dto.AgentOrderDraftResponse;

public record RepurchaseDraftResponse(
        long sourceOrderId,
        long sourceSkuId,
        int historicalQuantity,
        int requestedQuantity,
        AgentOrderDraftResponse orderDraft) {
}
