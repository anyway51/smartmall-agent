package com.smartmall.agent.controller;

import com.smartmall.agent.config.AgentEmbeddingProperties;
import com.smartmall.agent.config.AgentKnowledgeProperties;
import com.smartmall.agent.config.AgentProperties;
import com.smartmall.agent.config.AgentRerankProperties;
import com.smartmall.agent.dto.AgentBehaviorEvaluationResponse;
import com.smartmall.agent.dto.AgentChatRequest;
import com.smartmall.agent.dto.AgentEvaluationConfigurationResponse;
import com.smartmall.agent.dto.KnowledgeEvaluationRequest;
import com.smartmall.agent.dto.KnowledgeEvaluationResponse;
import com.smartmall.agent.knowledge.StoreKnowledgeService;
import com.smartmall.agent.service.ShoppingAgentService;
import com.smartmall.common.api.ApiResponse;
import com.smartmall.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@RestController
@RequestMapping("/api/v1/agent/evaluations")
@ConditionalOnProperty(
        prefix = "smartmall.agent.evaluation",
        name = "enabled",
        havingValue = "true")
@Tag(name = "Agent Evaluation", description = "Opt-in retrieval and Agent behavior evaluation APIs")
@SecurityRequirement(name = "bearerAuth")
public class AgentKnowledgeEvaluationController {

    private final StoreKnowledgeService knowledgeService;
    private final ShoppingAgentService shoppingAgentService;
    private final AgentProperties agentProperties;
    private final AgentKnowledgeProperties knowledgeProperties;
    private final AgentEmbeddingProperties embeddingProperties;
    private final AgentRerankProperties rerankProperties;

    public AgentKnowledgeEvaluationController(
            StoreKnowledgeService knowledgeService,
            ShoppingAgentService shoppingAgentService,
            AgentProperties agentProperties,
            AgentKnowledgeProperties knowledgeProperties,
            AgentEmbeddingProperties embeddingProperties,
            AgentRerankProperties rerankProperties) {
        this.knowledgeService = knowledgeService;
        this.shoppingAgentService = shoppingAgentService;
        this.agentProperties = agentProperties;
        this.knowledgeProperties = knowledgeProperties;
        this.embeddingProperties = embeddingProperties;
        this.rerankProperties = rerankProperties;
    }

    @PostMapping("/knowledge-search")
    @Operation(summary = "Evaluate one knowledge query with a selected retrieval strategy")
    public ApiResponse<KnowledgeEvaluationResponse> search(
            @Valid @RequestBody KnowledgeEvaluationRequest request) {
        int limit = request.limit() == null ? 3 : request.limit();
        var result = knowledgeService.searchForEvaluation(
                request.query(), limit, request.strategy());
        return ApiResponse.success(new KnowledgeEvaluationResponse(
                result.query(),
                request.strategy(),
                result.grounded(),
                result.matches().stream().map(match -> match.citation()).toList()));
    }

    @PostMapping("/behavior-chat")
    @Operation(summary = "Evaluate one real Agent turn and return a non-secret tool-call trace")
    public ApiResponse<AgentBehaviorEvaluationResponse> behaviorChat(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AgentChatRequest request) {
        return ApiResponse.success(shoppingAgentService.evaluate(user, request));
    }

    @GetMapping("/configuration")
    @Operation(summary = "Read the non-secret fixed configuration used by Agent evaluation")
    public ApiResponse<AgentEvaluationConfigurationResponse> configuration() {
        return ApiResponse.success(new AgentEvaluationConfigurationResponse(
                agentProperties.isEnabled(),
                agentProperties.getModel(),
                knowledgeProperties.isEnabled(),
                knowledgeProperties.getProvider(),
                knowledgeProperties.getTopK(),
                knowledgeProperties.getMinScore(),
                embeddingProperties.getModel(),
                rerankProperties.isEnabled(),
                rerankProperties.getModel(),
                rerankProperties.getCandidateLimit(),
                rerankProperties.getMinScore()));
    }
}
