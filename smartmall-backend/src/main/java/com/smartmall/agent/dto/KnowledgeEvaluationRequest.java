package com.smartmall.agent.dto;

import com.smartmall.agent.knowledge.KnowledgeSearchStrategy;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record KnowledgeEvaluationRequest(
        @NotBlank(message = "Query is required")
        @Size(max = 500, message = "Query must not exceed 500 characters")
        String query,

        @NotNull(message = "Search strategy is required")
        KnowledgeSearchStrategy strategy,

        @Min(value = 1, message = "Limit must be at least 1")
        @Max(value = 20, message = "Limit must not exceed 20")
        Integer limit) {
}
