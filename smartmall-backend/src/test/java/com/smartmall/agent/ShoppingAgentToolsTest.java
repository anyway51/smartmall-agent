package com.smartmall.agent;

import com.smartmall.agent.tool.AgentToolResult;
import com.smartmall.agent.tool.AgentToolCallTracker;
import com.smartmall.agent.tool.ShoppingAgentTools;
import com.smartmall.agent.tool.AgentTurnContext;
import com.smartmall.agent.order.AgentOrderDraftService;
import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.knowledge.KnowledgeCitation;
import com.smartmall.agent.knowledge.KnowledgeMatch;
import com.smartmall.agent.knowledge.KnowledgeSearchResponse;
import com.smartmall.agent.knowledge.StoreKnowledgeService;
import com.smartmall.agent.personalization.AgentCustomerInsightService;
import com.smartmall.agent.personalization.OrderStatusExplanationResponse;
import com.smartmall.agent.personalization.PersonalizedRecommendationResult;
import com.smartmall.agent.personalization.RepurchaseDraftResponse;
import com.smartmall.agent.personalization.UserPreferenceProfile;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.inventory.dto.InventoryResponse;
import com.smartmall.inventory.service.InventoryService;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.dto.SkuResponse;
import com.smartmall.product.recommendation.ProductRecommendationResponse;
import com.smartmall.product.recommendation.ProductRecommendationService;
import com.smartmall.product.recommendation.RecommendationCriteria;
import com.smartmall.product.recommendation.SkuComparisonResponse;
import com.smartmall.product.service.ProductService;
import com.smartmall.order.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShoppingAgentToolsTest {

    private ProductService productService;
    private InventoryService inventoryService;
    private ProductRecommendationService recommendationService;
    private AgentToolCallTracker toolCallTracker;
    private AgentTurnContext turnContext;
    private AgentOrderDraftService orderDraftService;
    private OrderService orderService;
    private AgentCustomerInsightService customerInsightService;
    private StoreKnowledgeService knowledgeService;
    private ShoppingAgentTools tools;

    @BeforeEach
    void setUp() {
        productService = mock(ProductService.class);
        inventoryService = mock(InventoryService.class);
        recommendationService = mock(ProductRecommendationService.class);
        toolCallTracker = mock(AgentToolCallTracker.class);
        turnContext = mock(AgentTurnContext.class);
        orderDraftService = mock(AgentOrderDraftService.class);
        orderService = mock(OrderService.class);
        customerInsightService = mock(AgentCustomerInsightService.class);
        knowledgeService = mock(StoreKnowledgeService.class);
        tools = new ShoppingAgentTools(
                productService,
                inventoryService,
                recommendationService,
                toolCallTracker,
                turnContext,
                orderDraftService,
                orderService,
                customerInsightService,
                knowledgeService);
    }

    @Test
    void shouldSearchOnlyOnSaleProductsThroughExistingService() {
        List<ProductSummaryResponse> products = List.of(
                new ProductSummaryResponse(1L, "SmartMall Mechanical Keyboard", "Hot-swappable"));
        when(productService.findProducts("keyboard")).thenReturn(products);

        AgentToolResult<List<ProductSummaryResponse>> result = tools.searchProducts("keyboard");

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(products);
        assertThat(result.message()).contains("1");
        verify(productService).findProducts("keyboard");
    }

    @Test
    void shouldReturnProductDetailWithActiveSkus() {
        ProductDetailResponse detail = new ProductDetailResponse(
                1L,
                "SmartMall Mechanical Keyboard",
                "Hot-swappable",
                "A compact keyboard",
                List.of(new SkuResponse(1L, "KB-87-BROWN", "87-key / Brown Switch", new BigDecimal("399.00"))));
        when(productService.findProduct(1L)).thenReturn(detail);

        AgentToolResult<ProductDetailResponse> result = tools.getProductDetail(1L);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(detail);
        verify(productService).findProduct(1L);
    }

    @Test
    void shouldReturnStructuredNotFoundResultInsteadOfEncouragingHallucination() {
        when(productService.findProduct(999L)).thenThrow(
                new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product 999 was not found"));

        AgentToolResult<ProductDetailResponse> result = tools.getProductDetail(999L);

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("PRODUCT_NOT_FOUND");
        assertThat(result.data()).isNull();
    }

    @Test
    void shouldReadLiveInventoryThroughExistingService() {
        InventoryResponse inventory = new InventoryResponse(1L, 25, LocalDateTime.now());
        when(inventoryService.getBySkuId(1L)).thenReturn(inventory);

        AgentToolResult<InventoryResponse> result = tools.getInventory(1L);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(inventory);
        verify(inventoryService).getBySkuId(1L);
    }

    @Test
    void shouldReturnStructuredInventoryNotFoundResult() {
        when(inventoryService.getBySkuId(999L)).thenThrow(
                new ResourceNotFoundException("INVENTORY_NOT_FOUND", "Inventory was not found"));

        AgentToolResult<InventoryResponse> result = tools.getInventory(999L);

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("INVENTORY_NOT_FOUND");
        assertThat(result.data()).isNull();
    }

    @Test
    void shouldRequireAtLeastOneRecommendationConstraint() {
        AgentToolResult<List<ProductRecommendationResponse>> result = tools.recommendProducts(
                null, null, null, null, null);

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("RECOMMENDATION_CRITERIA_REQUIRED");
    }

    @Test
    void shouldDelegateGroundedRecommendationToBackendService() {
        ProductRecommendationResponse recommendation = new ProductRecommendationResponse(
                1L, "Keyboard", 2L, "KB-SILENT", "Silent Red", new BigDecimal("459.00"),
                10, "KEYBOARD", "SmartMall", "Black", "WIRED", "SILENT_RED", "LOW",
                98, List.of("Matches quiet preference"));
        RecommendationCriteria criteria = new RecommendationCriteria(
                "KEYBOARD", new BigDecimal("500"), "office", "quiet");
        when(recommendationService.recommend(criteria, 3)).thenReturn(List.of(recommendation));

        AgentToolResult<List<ProductRecommendationResponse>> result = tools.recommendProducts(
                "KEYBOARD", new BigDecimal("500"), "office", "quiet", 3);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).containsExactly(recommendation);
        verify(recommendationService).recommend(criteria, 3);
    }

    @Test
    void shouldCompareAtLeastTwoLiveSkus() {
        List<SkuComparisonResponse> comparison = List.of(
                new SkuComparisonResponse(1L, "Keyboard", 1L, "KB-1", "Brown", new BigDecimal("399"),
                        20, "KEYBOARD", "SmartMall", "office", "mechanical", "Brown", "WIRED", "BROWN", "MEDIUM"),
                new SkuComparisonResponse(1L, "Keyboard", 2L, "KB-2", "Silent", new BigDecimal("459"),
                        10, "KEYBOARD", "SmartMall", "office", "quiet", "Black", "WIRED", "SILENT_RED", "LOW"));
        when(recommendationService.compareSkus(List.of(1L, 2L))).thenReturn(comparison);

        AgentToolResult<List<SkuComparisonResponse>> result = tools.compareSkus(List.of(1L, 2L));

        assertThat(result.success()).isTrue();
        assertThat(result.data()).hasSize(2);
        verify(recommendationService).compareSkus(List.of(1L, 2L));
    }

    @Test
    void shouldRejectMoreThanFourComparisonSkusBeforeCallingBusinessService() {
        AgentToolResult<List<SkuComparisonResponse>> result = tools.compareSkus(List.of(1L, 2L, 3L, 4L, 5L));

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("COMPARISON_REQUIRES_TWO_SKUS");
    }

    @Test
    void shouldReturnRankedAlternativesFromBackendService() {
        when(recommendationService.findAlternatives(17L, 2)).thenReturn(List.of());

        AgentToolResult<List<ProductRecommendationResponse>> result = tools.findSkuAlternatives(17L, 2);

        assertThat(result.success()).isTrue();
        assertThat(result.message()).contains("No in-stock alternative");
        verify(recommendationService).findAlternatives(17L, 2);
    }

    @Test
    void shouldListOnlyOrdersForAuthenticatedTurnUser() {
        when(turnContext.requireIdentity()).thenReturn(
                new AgentTurnContext.Identity(2L, "conversation-123"));
        when(orderService.list(2L)).thenReturn(List.of());

        AgentToolResult<List<com.smartmall.order.dto.OrderResponse>> result = tools.listMyOrders();

        assertThat(result.success()).isTrue();
        verify(orderService).list(2L);
    }

    @Test
    void shouldPrepareDraftWithoutExposingUserIdAsToolParameter() {
        when(turnContext.requireIdentity()).thenReturn(
                new AgentTurnContext.Identity(2L, "conversation-123"));
        AgentOrderDraftResponse draft = new AgentOrderDraftResponse(
                "a".repeat(32), "conversation-123", 4L, 6L,
                "Keyboard", "Quiet", 1, new BigDecimal("329"), new BigDecimal("329"),
                28, "WAITING_CONFIRMATION", 1, Instant.now().plusSeconds(600), null);
        when(orderDraftService.prepare(2L, "conversation-123", 6L, 1)).thenReturn(draft);

        AgentToolResult<AgentOrderDraftResponse> result = tools.prepareOrderDraft(6L, 1);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(draft);
        verify(turnContext).recordDraft(draft);
        verify(toolCallTracker).recordSku(6L);
    }

    @Test
    void shouldRejectInvalidDraftQuantityBeforeUsingTrustedIdentity() {
        AgentToolResult<AgentOrderDraftResponse> result = tools.prepareOrderDraft(6L, 100);

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("INVALID_DRAFT_REQUEST");
    }

    @Test
    void shouldRecommendFromAuthenticatedUsersPaidHistory() {
        when(turnContext.requireIdentity()).thenReturn(
                new AgentTurnContext.Identity(2L, "conversation-123"));
        ProductRecommendationResponse recommendation = new ProductRecommendationResponse(
                5L, "Mini Keyboard", 8L, "KB-MINI", "White", new BigDecimal("269"),
                35, "KEYBOARD", "SmartMall", "White", "BLUETOOTH", "SCISSOR", "LOW",
                80, List.of("Based on history"));
        PersonalizedRecommendationResult personalized = new PersonalizedRecommendationResult(
                new UserPreferenceProfile(2, List.of("keyboard"), List.of("smartmall"),
                        List.of("office"), List.of("quiet"), List.of(6L)),
                List.of(recommendation));
        when(customerInsightService.recommendForUser(2L, 3)).thenReturn(personalized);

        AgentToolResult<PersonalizedRecommendationResult> result = tools.recommendForMe(3);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(personalized);
        verify(toolCallTracker).recordSkus(List.of(8L));
    }

    @Test
    void shouldExplainOnlyAuthenticatedUsersOrderStatus() {
        when(turnContext.requireIdentity()).thenReturn(
                new AgentTurnContext.Identity(2L, "conversation-123"));
        com.smartmall.order.dto.OrderResponse order = new com.smartmall.order.dto.OrderResponse(
                178L, "SM-178", "PENDING_PAYMENT", new BigDecimal("329"), LocalDateTime.now(), List.of());
        OrderStatusExplanationResponse explanation = new OrderStatusExplanationResponse(
                order, "Awaiting payment", "Complete payment separately");
        when(customerInsightService.explainOrderStatus(2L, 178L)).thenReturn(explanation);

        AgentToolResult<OrderStatusExplanationResponse> result = tools.explainMyOrderStatus(178L);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(explanation);
        verify(customerInsightService).explainOrderStatus(2L, 178L);
    }

    @Test
    void shouldPrepareRepurchaseAsANewControlledDraft() {
        when(turnContext.requireIdentity()).thenReturn(
                new AgentTurnContext.Identity(2L, "conversation-123"));
        AgentOrderDraftResponse draft = new AgentOrderDraftResponse(
                "b".repeat(32), "conversation-123", 4L, 6L,
                "Keyboard", "Quiet", 1, new BigDecimal("329"), new BigDecimal("329"),
                28, "WAITING_CONFIRMATION", 1, Instant.now().plusSeconds(600), null);
        RepurchaseDraftResponse repurchase = new RepurchaseDraftResponse(178L, 6L, 1, 1, draft);
        when(customerInsightService.prepareRepurchase(2L, "conversation-123", 178L, 6L, null))
                .thenReturn(repurchase);

        AgentToolResult<RepurchaseDraftResponse> result = tools.prepareRepurchaseDraft(178L, 6L, null);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(repurchase);
        verify(turnContext).recordDraft(draft);
        verify(toolCallTracker).recordSku(6L);
    }

    @Test
    void shouldSearchGroundedStoreKnowledgeAndRecordSources() {
        KnowledgeMatch match = new KnowledgeMatch(
                "SmartMall 订单与取消规则",
                "取消与超时关单",
                "order-policy.md",
                "当前演示版本尚未实现订单取消。",
                0.87);
        KnowledgeSearchResponse response = new KnowledgeSearchResponse(
                "订单会自动取消吗", true, List.of(match));
        when(knowledgeService.search("订单会自动取消吗", 2)).thenReturn(response);

        AgentToolResult<KnowledgeSearchResponse> result = tools.searchStoreKnowledge("订单会自动取消吗", 2);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(response);
        verify(turnContext).recordKnowledgeSources(List.of(new KnowledgeCitation(
                "SmartMall 订单与取消规则",
                "取消与超时关单",
                "order-policy.md",
                0.87)));
    }

    @Test
    void shouldRejectBlankKnowledgeQuestion() {
        AgentToolResult<KnowledgeSearchResponse> result = tools.searchStoreKnowledge(" ", null);

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("KNOWLEDGE_QUERY_REQUIRED");
    }
}
