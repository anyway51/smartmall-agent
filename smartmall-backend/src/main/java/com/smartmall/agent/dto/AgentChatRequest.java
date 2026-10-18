package com.smartmall.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AgentChatRequest(
        @NotBlank(message = "Message is required")
        @Size(max = 2000, message = "Message must not exceed 2000 characters")
        String message,
        @Pattern(
                regexp = "^[A-Za-z0-9_-]{8,64}$",
                message = "Conversation ID must contain 8 to 64 letters, numbers, underscores or hyphens")
        String conversationId) {
}
