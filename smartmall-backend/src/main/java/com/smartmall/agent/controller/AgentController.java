package com.smartmall.agent.controller;

import com.smartmall.agent.dto.AgentChatRequest;
import com.smartmall.agent.dto.AgentChatResponse;
import com.smartmall.agent.dto.AgentOrderDraftConfirmationResponse;
import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.dto.ConfirmAgentOrderDraftRequest;
import com.smartmall.agent.memory.AgentConversationExecutor;
import com.smartmall.agent.order.AgentOrderDraftService;
import com.smartmall.agent.service.ShoppingAgentService;
import com.smartmall.common.api.ApiResponse;
import com.smartmall.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

@Validated
@RestController
@RequestMapping("/api/v1/agent")
@Tag(name = "Shopping Agent", description = "AI shopping assistant APIs")
@SecurityRequirement(name = "bearerAuth")
public class AgentController {

    private final ShoppingAgentService shoppingAgentService;
    private final AgentOrderDraftService orderDraftService;
    private final AgentConversationExecutor conversationExecutor;

    public AgentController(
            ShoppingAgentService shoppingAgentService,
            AgentOrderDraftService orderDraftService,
            AgentConversationExecutor conversationExecutor) {
        this.shoppingAgentService = shoppingAgentService;
        this.orderDraftService = orderDraftService;
        this.conversationExecutor = conversationExecutor;
    }

    @PostMapping("/chat")
    @Operation(summary = "Chat with the shopping assistant using optional short-term conversation memory")
    public ApiResponse<AgentChatResponse> chat(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AgentChatRequest request) {
        return ApiResponse.success(shoppingAgentService.chat(user, request));
    }

    @GetMapping("/order-drafts/{draftId}")
    @Operation(summary = "Read an order draft owned by the authenticated user and conversation")
    public ApiResponse<AgentOrderDraftResponse> getOrderDraft(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable @Pattern(regexp = "^[a-f0-9]{32}$", message = "Draft ID format is invalid") String draftId,
            @RequestParam
            @Pattern(
                    regexp = "^[A-Za-z0-9_-]{8,64}$",
                    message = "Conversation ID must contain 8 to 64 letters, numbers, underscores or hyphens")
            String conversationId) {
        return ApiResponse.success(orderDraftService.get(user.userId(), conversationId, draftId));
    }

    @PostMapping("/order-drafts/{draftId}/confirm")
    @Operation(summary = "Explicitly confirm an order draft; this creates an unpaid order but never performs payment")
    public ApiResponse<AgentOrderDraftConfirmationResponse> confirmOrderDraft(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable @Pattern(regexp = "^[a-f0-9]{32}$", message = "Draft ID format is invalid") String draftId,
            @Valid @RequestBody ConfirmAgentOrderDraftRequest request) {
        return ApiResponse.success(conversationExecutor.execute(
                user.userId(),
                request.conversationId(),
                () -> orderDraftService.confirm(user.userId(), request.conversationId(), draftId)));
    }
}
