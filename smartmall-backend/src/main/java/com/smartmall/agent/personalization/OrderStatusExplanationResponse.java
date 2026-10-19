package com.smartmall.agent.personalization;

import com.smartmall.order.dto.OrderResponse;

public record OrderStatusExplanationResponse(
        OrderResponse order,
        String meaning,
        String nextAction) {
}
