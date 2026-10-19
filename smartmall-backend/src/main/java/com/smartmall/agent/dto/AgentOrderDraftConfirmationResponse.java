package com.smartmall.agent.dto;

import com.smartmall.order.dto.OrderResponse;

public record AgentOrderDraftConfirmationResponse(
        String outcome,
        String message,
        AgentOrderDraftResponse draft,
        OrderResponse order) {
}
