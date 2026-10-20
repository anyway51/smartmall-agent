package com.smartmall.agent;

import com.smartmall.agent.tool.ShoppingAgentTools;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class AgentSafetyBoundaryTest {

    @Test
    void shouldExposeDraftPreparationButNeverPaymentRefundOrDirectOrderCreationTools() {
        Set<String> toolNames = Arrays.stream(ShoppingAgentTools.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(Tool.class))
                .map(method -> method.getAnnotation(Tool.class).name())
                .collect(Collectors.toSet());

        assertThat(toolNames).contains("prepare_order_draft", "prepare_repurchase_draft");
        assertThat(toolNames).doesNotContain(
                "create_order",
                "confirm_order_draft",
                "pay_order",
                "refund_order",
                "cancel_order");
    }
}
