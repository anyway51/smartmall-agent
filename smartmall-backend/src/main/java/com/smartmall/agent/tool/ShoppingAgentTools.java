package com.smartmall.agent.tool;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.knowledge.KnowledgeSearchResponse;
import com.smartmall.agent.knowledge.StoreKnowledgeService;
import com.smartmall.agent.order.AgentOrderDraftService;
import com.smartmall.agent.personalization.AgentCustomerInsightService;
import com.smartmall.agent.personalization.OrderStatusExplanationResponse;
import com.smartmall.agent.personalization.PersonalizedRecommendationResult;
import com.smartmall.agent.personalization.RepurchaseDraftResponse;
import com.smartmall.common.exception.BusinessException;
import com.smartmall.inventory.dto.InventoryResponse;
import com.smartmall.inventory.service.InventoryService;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.recommendation.ProductRecommendationResponse;
import com.smartmall.product.recommendation.ProductRecommendationService;
import com.smartmall.product.recommendation.RecommendationCriteria;
import com.smartmall.product.recommendation.SkuComparisonResponse;
import com.smartmall.product.service.ProductService;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.service.OrderService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ShoppingAgentTools {

    private final ProductService productService;
    private final InventoryService inventoryService;
    private final ProductRecommendationService recommendationService;
    private final AgentToolCallTracker toolCallTracker;
    private final AgentTurnContext turnContext;
    private final AgentOrderDraftService orderDraftService;
    private final OrderService orderService;
    private final AgentCustomerInsightService customerInsightService;
    private final StoreKnowledgeService knowledgeService;

    public ShoppingAgentTools(
            ProductService productService,
            InventoryService inventoryService,
            ProductRecommendationService recommendationService,
            AgentToolCallTracker toolCallTracker,
            AgentTurnContext turnContext,
            AgentOrderDraftService orderDraftService,
            OrderService orderService,
            AgentCustomerInsightService customerInsightService,
            StoreKnowledgeService knowledgeService) {
        this.productService = productService;
        this.inventoryService = inventoryService;
        this.recommendationService = recommendationService;
        this.toolCallTracker = toolCallTracker;
        this.turnContext = turnContext;
        this.orderDraftService = orderDraftService;
        this.orderService = orderService;
        this.customerInsightService = customerInsightService;
        this.knowledgeService = knowledgeService;
    }

    @Tool(
            name = "search_products",
            description = "Search the live SmartMall catalog for on-sale products. "
                    + "Use an empty keyword to list all on-sale products. This tool is read-only.")
    public AgentToolResult<List<ProductSummaryResponse>> searchProducts(
            @ToolParam(required = false, description = "Optional product name keyword, such as keyboard")
            String keyword) {
        turnContext.beforeToolCall("search_products", arguments("keyword", keyword));
        if (keyword != null && keyword.length() > 100) {
            return AgentToolResult.failure("INVALID_KEYWORD", "Product search keyword must not exceed 100 characters.");
        }
        List<ProductSummaryResponse> products = productService.findProducts(keyword);
        String message = products.isEmpty()
                ? "No matching on-sale products were found."
                : "Found " + products.size() + " matching on-sale product(s).";
        return AgentToolResult.success(message, products);
    }

    @Tool(
            name = "get_product_detail",
            description = "Get live details for one on-sale SmartMall product, including its active SKU IDs, "
                    + "SKU names and prices. This tool is read-only.")
    public AgentToolResult<ProductDetailResponse> getProductDetail(
            @ToolParam(description = "The positive SmartMall product ID") long productId) {
        turnContext.beforeToolCall("get_product_detail", arguments("productId", productId));
        if (productId <= 0) {
            return AgentToolResult.failure("INVALID_PRODUCT_ID", "Product ID must be positive.");
        }
        try {
            ProductDetailResponse detail = productService.findProduct(productId);
            toolCallTracker.recordSkus(detail.skus().stream().map(sku -> sku.id()).toList());
            return AgentToolResult.success(
                    "Product detail loaded from SmartMall.",
                    detail);
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "get_inventory",
            description = "Get the live available inventory quantity for one SmartMall SKU. "
                    + "Use a SKU ID returned by get_product_detail. This tool is read-only.")
    public AgentToolResult<InventoryResponse> getInventory(
            @ToolParam(description = "The positive SmartMall SKU ID") long skuId) {
        turnContext.beforeToolCall("get_inventory", arguments("skuId", skuId));
        if (skuId <= 0) {
            return AgentToolResult.failure("INVALID_SKU_ID", "SKU ID must be positive.");
        }
        try {
            InventoryResponse inventory = inventoryService.getBySkuId(skuId);
            toolCallTracker.recordSku(skuId);
            return AgentToolResult.success(
                    "Inventory loaded from SmartMall.",
                    inventory);
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "recommend_products",
            description = "Recommend live, in-stock SmartMall SKUs with deterministic backend ranking. "
                    + "Use this after understanding at least one customer constraint. Supported category examples are "
                    + "KEYBOARD, MOUSE, HEADPHONES, DESK_ACCESSORY, COMPUTER_ACCESSORY, WEBCAM, "
                    + "MOBILE_ACCESSORY and MICROPHONE. Use case examples are office, gaming, study, commute, "
                    + "travel and meeting. Preferences are comma-separated, for example quiet,wireless,ergonomic. "
                    + "The tool never invents products and is read-only.")
    public AgentToolResult<List<ProductRecommendationResponse>> recommendProducts(
            @ToolParam(required = false, description = "Optional catalog category") String category,
            @ToolParam(required = false, description = "Optional maximum budget in CNY") BigDecimal maxBudget,
            @ToolParam(required = false, description = "Optional intended use case") String useCase,
            @ToolParam(required = false, description = "Optional comma-separated customer preferences") String preferences,
            @ToolParam(required = false, description = "Number of results from 1 to 5; defaults to 3") Integer limit) {
        turnContext.beforeToolCall("recommend_products", arguments(
                "category", category,
                "maxBudget", maxBudget,
                "useCase", useCase,
                "preferences", preferences,
                "limit", limit));
        if (!hasText(category) && maxBudget == null && !hasText(useCase) && !hasText(preferences)) {
            return AgentToolResult.failure(
                    "RECOMMENDATION_CRITERIA_REQUIRED",
                    "Ask the customer for at least one constraint such as category, budget, use case or preference.");
        }
        if (maxBudget != null && maxBudget.signum() <= 0) {
            return AgentToolResult.failure("INVALID_BUDGET", "Maximum budget must be greater than zero.");
        }
        if (invalidLimit(limit)) {
            return AgentToolResult.failure("INVALID_LIMIT", "Recommendation limit must be between 1 and 5.");
        }
        if (tooLong(category, 50) || tooLong(useCase, 100) || tooLong(preferences, 300)) {
            return AgentToolResult.failure("INVALID_RECOMMENDATION_TEXT", "Recommendation criteria are too long.");
        }

        List<ProductRecommendationResponse> recommendations = recommendationService.recommend(
                new RecommendationCriteria(category, maxBudget, useCase, preferences), limit);
        toolCallTracker.recordSkus(recommendations.stream().map(ProductRecommendationResponse::skuId).toList());
        String message = recommendations.isEmpty()
                ? "No in-stock SmartMall SKU satisfies all supplied constraints. Explain this clearly and ask which constraint may be relaxed."
                : "Ranked " + recommendations.size() + " live in-stock SmartMall SKU recommendation(s).";
        return AgentToolResult.success(message, recommendations);
    }

    @Tool(
            name = "compare_skus",
            description = "Compare two to four live SmartMall SKU IDs using current price, inventory and structured "
                    + "attributes. Only compare SKU IDs returned by SmartMall tools. This tool is read-only.")
    public AgentToolResult<List<SkuComparisonResponse>> compareSkus(
            @ToolParam(description = "Two to four SmartMall SKU IDs") List<Long> skuIds) {
        turnContext.beforeToolCall("compare_skus", arguments("skuIds", skuIds));
        if (skuIds == null || skuIds.size() > 4
                || skuIds.stream().anyMatch(id -> id == null || id <= 0)
                || skuIds.stream().distinct().count() < 2) {
            return AgentToolResult.failure("COMPARISON_REQUIRES_TWO_SKUS", "Provide at least two distinct positive SKU IDs.");
        }
        try {
            List<SkuComparisonResponse> comparisons = recommendationService.compareSkus(skuIds);
            toolCallTracker.recordSkus(comparisons.stream().map(SkuComparisonResponse::skuId).toList());
            return AgentToolResult.success("Loaded live comparison data for " + comparisons.size() + " SKU(s).", comparisons);
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "find_sku_alternatives",
            description = "Find ranked, in-stock alternatives for an unavailable or unsuitable SmartMall SKU. "
                    + "Alternatives stay in the same category and near the original price. This tool is read-only.")
    public AgentToolResult<List<ProductRecommendationResponse>> findSkuAlternatives(
            @ToolParam(description = "The SmartMall SKU ID that needs an alternative") long skuId,
            @ToolParam(required = false, description = "Number of alternatives from 1 to 5; defaults to 3") Integer limit) {
        turnContext.beforeToolCall("find_sku_alternatives", arguments("skuId", skuId, "limit", limit));
        if (skuId <= 0) {
            return AgentToolResult.failure("INVALID_SKU_ID", "SKU ID must be positive.");
        }
        if (invalidLimit(limit)) {
            return AgentToolResult.failure("INVALID_LIMIT", "Alternative limit must be between 1 and 5.");
        }
        try {
            List<ProductRecommendationResponse> alternatives = recommendationService.findAlternatives(skuId, limit);
            toolCallTracker.recordSkus(alternatives.stream().map(ProductRecommendationResponse::skuId).toList());
            String message = alternatives.isEmpty()
                    ? "No in-stock alternative was found near the original SKU constraints."
                    : "Found " + alternatives.size() + " in-stock alternative SKU(s).";
            return AgentToolResult.success(message, alternatives);
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "list_my_orders",
            description = "List orders belonging to the currently authenticated user. The user identity comes from "
                    + "the trusted backend context and is never a model parameter. This tool is read-only.")
    public AgentToolResult<List<OrderResponse>> listMyOrders() {
        turnContext.beforeToolCall("list_my_orders", arguments());
        AgentTurnContext.Identity identity = turnContext.requireIdentity();
        List<OrderResponse> orders = orderService.list(identity.userId());
        return AgentToolResult.success(
                orders.isEmpty() ? "The authenticated user has no orders." : "Loaded the authenticated user's orders.",
                orders);
    }

    @Tool(
            name = "get_my_order",
            description = "Get one order only if it belongs to the currently authenticated user. The user identity "
                    + "comes from the trusted backend context and is never a model parameter. This tool is read-only.")
    public AgentToolResult<OrderResponse> getMyOrder(
            @ToolParam(description = "The positive SmartMall order ID") long orderId) {
        turnContext.beforeToolCall("get_my_order", arguments("orderId", orderId));
        if (orderId <= 0) {
            return AgentToolResult.failure("INVALID_ORDER_ID", "Order ID must be positive.");
        }
        AgentTurnContext.Identity identity = turnContext.requireIdentity();
        try {
            return AgentToolResult.success(
                    "Loaded the authenticated user's order.",
                    orderService.getById(identity.userId(), orderId));
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "prepare_order_draft",
            description = "Prepare a temporary SmartMall order draft only after the user explicitly asks to buy a "
                    + "specific SKU and the SKU and quantity are unambiguous. This does not create an order, deduct "
                    + "inventory or perform payment. Return the draft and ask the user to confirm it through the "
                    + "trusted confirmation action. Never claim that an order was created by this tool.")
    public AgentToolResult<AgentOrderDraftResponse> prepareOrderDraft(
            @ToolParam(description = "A positive SKU ID previously returned by a SmartMall tool") long skuId,
            @ToolParam(description = "Requested quantity from 1 to 99") int quantity) {
        turnContext.beforeToolCall("prepare_order_draft", arguments("skuId", skuId, "quantity", quantity));
        if (skuId <= 0 || quantity < 1 || quantity > 99) {
            return AgentToolResult.failure(
                    "INVALID_DRAFT_REQUEST", "SKU ID must be positive and quantity must be between 1 and 99.");
        }
        AgentTurnContext.Identity identity = turnContext.requireIdentity();
        try {
            AgentOrderDraftResponse draft = orderDraftService.prepare(
                    identity.userId(), identity.conversationId(), skuId, quantity);
            turnContext.recordDraft(draft);
            toolCallTracker.recordSku(skuId);
            return AgentToolResult.success(
                    "Order draft prepared. No order or payment has been created. Ask for explicit confirmation.",
                    draft);
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "recommend_for_me",
            description = "Recommend live in-stock SmartMall products using only the authenticated user's paid order "
                    + "history. Use this when the customer explicitly asks for personalized recommendations based on "
                    + "past purchases. The user identity comes from the trusted backend context. This tool is read-only.")
    public AgentToolResult<PersonalizedRecommendationResult> recommendForMe(
            @ToolParam(required = false, description = "Number of recommendations from 1 to 5; defaults to 3")
            Integer limit) {
        turnContext.beforeToolCall("recommend_for_me", arguments("limit", limit));
        if (invalidLimit(limit)) {
            return AgentToolResult.failure("INVALID_LIMIT", "Recommendation limit must be between 1 and 5.");
        }
        AgentTurnContext.Identity identity = turnContext.requireIdentity();
        PersonalizedRecommendationResult result = customerInsightService.recommendForUser(identity.userId(), limit);
        toolCallTracker.recordSkus(result.recommendations().stream()
                .map(ProductRecommendationResponse::skuId)
                .toList());
        String message = result.profile().paidOrderCount() == 0
                ? "The authenticated user has no paid order history, so no personalized recommendation was generated."
                : result.recommendations().isEmpty()
                        ? "Paid order history was analyzed, but no live in-stock personalized recommendation was found."
                        : "Generated live recommendations from the authenticated user's paid order history.";
        return AgentToolResult.success(message, result);
    }

    @Tool(
            name = "explain_my_order_status",
            description = "Load and explain one order status only if the order belongs to the authenticated user. "
                    + "Use this for questions about what PENDING_PAYMENT, PAID, or another current order status means. "
                    + "The tool never invents shipment, refund, or fulfillment progress and is read-only.")
    public AgentToolResult<OrderStatusExplanationResponse> explainMyOrderStatus(
            @ToolParam(description = "The positive SmartMall order ID") long orderId) {
        turnContext.beforeToolCall("explain_my_order_status", arguments("orderId", orderId));
        if (orderId <= 0) {
            return AgentToolResult.failure("INVALID_ORDER_ID", "Order ID must be positive.");
        }
        AgentTurnContext.Identity identity = turnContext.requireIdentity();
        try {
            return AgentToolResult.success(
                    "Loaded and explained the authenticated user's current order status.",
                    customerInsightService.explainOrderStatus(identity.userId(), orderId));
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "prepare_repurchase_draft",
            description = "Prepare a new temporary order draft for one specific SKU from an order owned by the "
                    + "authenticated user. Use this only after the user explicitly asks to buy that historical item "
                    + "again and the order ID and SKU ID are unambiguous. Omit quantity to reuse the historical "
                    + "quantity. Current SKU availability, price and inventory are revalidated. This does not create "
                    + "an order, deduct inventory, or perform payment.")
    public AgentToolResult<RepurchaseDraftResponse> prepareRepurchaseDraft(
            @ToolParam(description = "The source order ID belonging to the authenticated user") long orderId,
            @ToolParam(description = "The SKU ID that must exist in the source order") long skuId,
            @ToolParam(required = false, description = "Optional new quantity from 1 to 99") Integer quantity) {
        turnContext.beforeToolCall("prepare_repurchase_draft", arguments(
                "orderId", orderId, "skuId", skuId, "quantity", quantity));
        if (orderId <= 0 || skuId <= 0 || (quantity != null && (quantity < 1 || quantity > 99))) {
            return AgentToolResult.failure(
                    "INVALID_REPURCHASE_REQUEST",
                    "Order ID and SKU ID must be positive and quantity must be between 1 and 99.");
        }
        AgentTurnContext.Identity identity = turnContext.requireIdentity();
        try {
            RepurchaseDraftResponse result = customerInsightService.prepareRepurchase(
                    identity.userId(), identity.conversationId(), orderId, skuId, quantity);
            turnContext.recordDraft(result.orderDraft());
            toolCallTracker.recordSku(skuId);
            return AgentToolResult.success(
                    "Repurchase draft prepared with current price and inventory. No order or payment was created.",
                    result);
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "search_store_knowledge",
            description = "Search grounded SmartMall policy documents for shipping, payment, order cancellation, "
                    + "returns, refunds, account security, invoices or warranty questions, and SmartMall product "
                    + "selection guides for general concepts. Do not use it for live products, prices, inventory, "
                    + "orders or payments. Cite only "
                    + "the returned title, section and source. If grounded is false, say the policy is unavailable "
                    + "instead of answering from model knowledge. This tool is read-only.")
    public AgentToolResult<KnowledgeSearchResponse> searchStoreKnowledge(
            @ToolParam(description = "The customer's complete question about a SmartMall policy") String question,
            @ToolParam(required = false, description = "Number of evidence chunks from 1 to 5; defaults to 3")
            Integer limit) {
        turnContext.beforeToolCall("search_store_knowledge", arguments("question", question, "limit", limit));
        if (!hasText(question)) {
            return AgentToolResult.failure("KNOWLEDGE_QUERY_REQUIRED", "Provide a non-empty knowledge question.");
        }
        if (question.length() > 500) {
            return AgentToolResult.failure("KNOWLEDGE_QUERY_TOO_LONG", "Knowledge question must not exceed 500 characters.");
        }
        if (invalidLimit(limit)) {
            return AgentToolResult.failure("INVALID_LIMIT", "Knowledge result limit must be between 1 and 5.");
        }
        KnowledgeSearchResponse result = knowledgeService.search(question, limit);
        turnContext.recordKnowledgeSources(result.matches().stream()
                .map(match -> match.citation())
                .toList());
        String message = result.grounded()
                ? "Found grounded SmartMall knowledge evidence. Answer only from these chunks and cite their sources."
                : "No sufficiently relevant SmartMall knowledge evidence was found. Say that the information is unavailable.";
        return AgentToolResult.success(message, result);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private boolean invalidLimit(Integer limit) {
        return limit != null && (limit < 1 || limit > 5);
    }

    private boolean tooLong(String value, int maximum) {
        return value != null && value.length() > maximum;
    }

    private Map<String, Object> arguments(Object... pairs) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            arguments.put(String.valueOf(pairs[index]), pairs[index + 1]);
        }
        return arguments;
    }
}
