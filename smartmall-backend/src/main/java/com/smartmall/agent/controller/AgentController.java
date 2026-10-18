package com.smartmall.agent.controller;

import com.smartmall.agent.dto.AgentChatRequest;
import com.smartmall.agent.dto.AgentChatResponse;
import com.smartmall.agent.service.ShoppingAgentService;
import com.smartmall.common.api.ApiResponse;
import com.smartmall.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agent")
@Tag(name = "Shopping Agent", description = "AI shopping assistant APIs")
@SecurityRequirement(name = "bearerAuth")
public class AgentController {

    private final ShoppingAgentService shoppingAgentService;

    public AgentController(ShoppingAgentService shoppingAgentService) {
        this.shoppingAgentService = shoppingAgentService;
    }

    @PostMapping("/chat")
    @Operation(summary = "Chat with the shopping assistant using optional short-term conversation memory")
    public ApiResponse<AgentChatResponse> chat(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AgentChatRequest request) {
        return ApiResponse.success(shoppingAgentService.chat(user, request));
    }
}
