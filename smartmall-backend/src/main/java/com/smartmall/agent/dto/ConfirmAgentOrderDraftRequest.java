package com.smartmall.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ConfirmAgentOrderDraftRequest(
        @NotBlank(message = "Conversation ID is required")
        @Pattern(
                regexp = "^[A-Za-z0-9_-]{8,64}$",
                message = "Conversation ID must contain 8 to 64 letters, numbers, underscores or hyphens")
        String conversationId) {
}
