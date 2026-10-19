package com.smartmall.agent.personalization;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.order.AgentOrderDraftService;
import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.order.dto.OrderItemResponse;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.service.OrderService;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.CatalogSku;
import com.smartmall.product.recommendation.ProductRecommendationResponse;
import com.smartmall.product.recommendation.ProductRecommendationService;
import com.smartmall.product.recommendation.RecommendationCriteria;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class AgentCustomerInsightService {

    private static final int MAX_HISTORY_ORDERS = 20;
    private static final int MAX_PROFILE_VALUES = 3;

    private final OrderService orderService;
    private final ProductMapper productMapper;
    private final ProductRecommendationService recommendationService;
    private final AgentOrderDraftService orderDraftService;

    public AgentCustomerInsightService(
            OrderService orderService,
            ProductMapper productMapper,
            ProductRecommendationService recommendationService,
            AgentOrderDraftService orderDraftService) {
        this.orderService = orderService;
        this.productMapper = productMapper;
        this.recommendationService = recommendationService;
        this.orderDraftService = orderDraftService;
    }

    public PersonalizedRecommendationResult recommendForUser(long userId, Integer requestedLimit) {
        List<OrderResponse> paidOrders = paidOrders(userId);
        UserPreferenceProfile profile = buildProfile(paidOrders);
        if (profile.paidOrderCount() == 0 || profile.categories().isEmpty()) {
            return new PersonalizedRecommendationResult(profile, List.of());
        }

        RecommendationCriteria criteria = new RecommendationCriteria(
                profile.categories().get(0),
                null,
                firstOrNull(profile.useCases()),
                String.join(",", profile.preferences()));
        int limit = normalizeLimit(requestedLimit);
        Set<Long> purchasedProductIds = purchasedProductIds(paidOrders);
        List<ProductRecommendationResponse> candidates = recommendationService.recommend(criteria, 5);
        List<ProductRecommendationResponse> fresh = candidates.stream()
                .filter(candidate -> !purchasedProductIds.contains(candidate.productId()))
                .limit(limit)
                .map(this::markPersonalized)
                .toList();
        if (!fresh.isEmpty()) {
            return new PersonalizedRecommendationResult(profile, fresh);
        }
        return new PersonalizedRecommendationResult(
                profile,
                candidates.stream().limit(limit).map(this::markPersonalized).toList());
    }

    public OrderStatusExplanationResponse explainOrderStatus(long userId, long orderId) {
        OrderResponse order = orderService.getById(userId, orderId);
        return switch (order.status()) {
            case "PENDING_PAYMENT" -> new OrderStatusExplanationResponse(
                    order,
                    "The order was created and inventory was deducted, but payment has not been completed.",
                    "The authenticated user may complete payment through the separate payment action.");
            case "PAID" -> new OrderStatusExplanationResponse(
                    order,
                    "Payment was completed successfully. SmartMall currently has no shipment-tracking workflow.",
                    "No payment action is needed. Wait for future fulfillment capabilities.");
            default -> new OrderStatusExplanationResponse(
                    order,
                    "The order is currently in status " + order.status() + ".",
                    "Use the status shown by the order service; the Agent must not invent fulfillment progress.");
        };
    }

    public RepurchaseDraftResponse prepareRepurchase(
            long userId,
            String conversationId,
            long orderId,
            long skuId,
            Integer requestedQuantity) {
        OrderResponse sourceOrder = orderService.getById(userId, orderId);
        if (!"PAID".equals(sourceOrder.status())) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "ORDER_NOT_REPURCHASABLE",
                    "Only items from a paid order can be purchased again through this tool");
        }
        OrderItemResponse sourceItem = sourceOrder.items().stream()
                .filter(item -> item.skuId() == skuId)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ORDER_ITEM_NOT_FOUND",
                        "SKU " + skuId + " was not found in order " + orderId));
        int quantity = requestedQuantity == null ? sourceItem.quantity() : requestedQuantity;
        AgentOrderDraftResponse draft = orderDraftService.prepare(userId, conversationId, skuId, quantity);
        return new RepurchaseDraftResponse(
                orderId,
                skuId,
                sourceItem.quantity(),
                quantity,
                draft);
    }

    private List<OrderResponse> paidOrders(long userId) {
        return orderService.list(userId).stream()
                .filter(order -> "PAID".equals(order.status()))
                .limit(MAX_HISTORY_ORDERS)
                .toList();
    }

    private UserPreferenceProfile buildProfile(List<OrderResponse> paidOrders) {
        Map<String, Integer> categoryCounts = new HashMap<>();
        Map<String, Integer> brandCounts = new HashMap<>();
        Map<String, Integer> useCaseCounts = new HashMap<>();
        Map<String, Integer> preferenceCounts = new HashMap<>();
        Set<Long> purchasedSkuIds = new LinkedHashSet<>();

        paidOrders.stream()
                .flatMap(order -> order.items().stream())
                .forEach(item -> {
                    purchasedSkuIds.add(item.skuId());
                    productMapper.findRecommendationSkuById(item.skuId()).ifPresent(sku -> {
                        int weight = Math.max(1, item.quantity());
                        increment(categoryCounts, sku.getCategory(), weight);
                        increment(brandCounts, sku.getBrand(), weight);
                        incrementDelimited(useCaseCounts, sku.getUseCases(), weight);
                        incrementDelimited(preferenceCounts, sku.getTags(), weight);
                    });
                });

        return new UserPreferenceProfile(
                paidOrders.size(),
                topValues(categoryCounts),
                topValues(brandCounts),
                topValues(useCaseCounts),
                topValues(preferenceCounts),
                List.copyOf(purchasedSkuIds));
    }

    private Set<Long> purchasedProductIds(List<OrderResponse> paidOrders) {
        Set<Long> productIds = new LinkedHashSet<>();
        paidOrders.forEach(order -> order.items().forEach(item -> productIds.add(item.productId())));
        return productIds;
    }

    private ProductRecommendationResponse markPersonalized(ProductRecommendationResponse candidate) {
        List<String> reasons = new ArrayList<>(candidate.reasons());
        reasons.add("Ranked from the authenticated user's paid order history");
        return new ProductRecommendationResponse(
                candidate.productId(), candidate.productName(), candidate.skuId(), candidate.skuCode(),
                candidate.skuName(), candidate.price(), candidate.availableQuantity(), candidate.category(),
                candidate.brand(), candidate.color(), candidate.connectionType(), candidate.switchType(),
                candidate.noiseLevel(), candidate.score(), List.copyOf(reasons));
    }

    private List<String> topValues(Map<String, Integer> counts) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(MAX_PROFILE_VALUES)
                .map(Map.Entry::getKey)
                .toList();
    }

    private void incrementDelimited(Map<String, Integer> counts, String value, int weight) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        for (String part : value.split("[,，;；]")) {
            increment(counts, part, weight);
        }
    }

    private void increment(Map<String, Integer> counts, String value, int weight) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        counts.merge(normalized, weight, Integer::sum);
    }

    private String firstOrNull(List<String> values) {
        return values.isEmpty() ? null : values.get(0);
    }

    private int normalizeLimit(Integer requestedLimit) {
        return requestedLimit == null ? 3 : Math.max(1, Math.min(5, requestedLimit));
    }
}
