package com.smartmall.agent;

import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.order.AgentOrderDraftService;
import com.smartmall.agent.personalization.AgentCustomerInsightService;
import com.smartmall.agent.personalization.OrderStatusExplanationResponse;
import com.smartmall.agent.personalization.PersonalizedRecommendationResult;
import com.smartmall.agent.personalization.RepurchaseDraftResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentCustomerInsightServiceTest {

    private OrderService orderService;
    private ProductMapper productMapper;
    private ProductRecommendationService recommendationService;
    private AgentOrderDraftService orderDraftService;
    private AgentCustomerInsightService service;

    @BeforeEach
    void setUp() {
        orderService = mock(OrderService.class);
        productMapper = mock(ProductMapper.class);
        recommendationService = mock(ProductRecommendationService.class);
        orderDraftService = mock(AgentOrderDraftService.class);
        service = new AgentCustomerInsightService(
                orderService, productMapper, recommendationService, orderDraftService);
    }

    @Test
    void shouldBuildProfileOnlyFromPaidOrdersAndRecommendFreshProducts() {
        OrderResponse paid = order(10L, "PAID", item(6L, 4L, 2));
        OrderResponse pending = order(11L, "PENDING_PAYMENT", item(12L, 7L, 5));
        when(orderService.list(2L)).thenReturn(List.of(pending, paid));
        when(productMapper.findRecommendationSkuById(6L)).thenReturn(Optional.of(catalogSku()));
        RecommendationCriteria expected = new RecommendationCriteria(
                "keyboard", null, "office", "quiet,办公,静音");
        ProductRecommendationResponse candidate = recommendation(5L, 8L);
        when(recommendationService.recommend(expected, 5)).thenReturn(List.of(candidate));

        PersonalizedRecommendationResult result = service.recommendForUser(2L, 3);

        assertThat(result.profile().paidOrderCount()).isEqualTo(1);
        assertThat(result.profile().categories()).containsExactly("keyboard");
        assertThat(result.profile().purchasedSkuIds()).containsExactly(6L);
        assertThat(result.recommendations()).hasSize(1);
        assertThat(result.recommendations().get(0).reasons()).contains(
                "Ranked from the authenticated user's paid order history");
        verify(productMapper, never()).findRecommendationSkuById(12L);
        verify(recommendationService).recommend(expected, 5);
    }

    @Test
    void shouldReturnEmptyProfileWhenUserHasNoPaidOrders() {
        when(orderService.list(2L)).thenReturn(List.of(
                order(11L, "PENDING_PAYMENT", item(12L, 7L, 1))));

        PersonalizedRecommendationResult result = service.recommendForUser(2L, 3);

        assertThat(result.profile().paidOrderCount()).isZero();
        assertThat(result.recommendations()).isEmpty();
        verify(recommendationService, never()).recommend(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldExplainPendingPaymentWithoutClaimingPaymentOrShipment() {
        OrderResponse order = order(178L, "PENDING_PAYMENT", item(6L, 4L, 1));
        when(orderService.getById(2L, 178L)).thenReturn(order);

        OrderStatusExplanationResponse result = service.explainOrderStatus(2L, 178L);

        assertThat(result.order()).isEqualTo(order);
        assertThat(result.meaning()).contains("payment has not been completed");
        assertThat(result.nextAction()).contains("separate payment action");
    }

    @Test
    void shouldPrepareRepurchaseUsingCurrentDraftValidation() {
        OrderResponse order = order(178L, "PAID", item(6L, 4L, 2));
        when(orderService.getById(2L, 178L)).thenReturn(order);
        AgentOrderDraftResponse draft = draft(6L, 1);
        when(orderDraftService.prepare(2L, "conversation-123", 6L, 1)).thenReturn(draft);

        RepurchaseDraftResponse result = service.prepareRepurchase(
                2L, "conversation-123", 178L, 6L, 1);

        assertThat(result.sourceOrderId()).isEqualTo(178L);
        assertThat(result.historicalQuantity()).isEqualTo(2);
        assertThat(result.requestedQuantity()).isEqualTo(1);
        assertThat(result.orderDraft()).isEqualTo(draft);
        verify(orderDraftService).prepare(2L, "conversation-123", 6L, 1);
    }

    @Test
    void shouldRejectSkuThatWasNotInSourceOrder() {
        when(orderService.getById(2L, 178L)).thenReturn(
                order(178L, "PAID", item(6L, 4L, 1)));

        assertThatThrownBy(() -> service.prepareRepurchase(
                2L, "conversation-123", 178L, 12L, 1))
                .isInstanceOf(ResourceNotFoundException.class)
                .extracting(exception -> ((ResourceNotFoundException) exception).getCode())
                .isEqualTo("ORDER_ITEM_NOT_FOUND");
        verify(orderDraftService, never()).prepare(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void shouldRejectRepurchaseFromAnUnpaidOrder() {
        when(orderService.getById(2L, 178L)).thenReturn(
                order(178L, "PENDING_PAYMENT", item(6L, 4L, 1)));

        assertThatThrownBy(() -> service.prepareRepurchase(
                2L, "conversation-123", 178L, 6L, null))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getCode())
                .isEqualTo("ORDER_NOT_REPURCHASABLE");
        verify(orderDraftService, never()).prepare(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    private OrderResponse order(long id, String status, OrderItemResponse item) {
        return new OrderResponse(
                id, "SM-" + id, status, item.lineAmount(), LocalDateTime.now(), List.of(item));
    }

    private OrderItemResponse item(long skuId, long productId, int quantity) {
        BigDecimal price = new BigDecimal("329.00");
        return new OrderItemResponse(
                skuId, productId, "Keyboard", "Quiet", price, quantity,
                price.multiply(BigDecimal.valueOf(quantity)));
    }

    private CatalogSku catalogSku() {
        CatalogSku sku = new CatalogSku();
        sku.setProductId(4L);
        sku.setProductName("Ergo Quiet Keyboard");
        sku.setSkuId(6L);
        sku.setSkuCode("KB-ERGO-GRAY");
        sku.setSkuName("Gray");
        sku.setPrice(new BigDecimal("329"));
        sku.setAvailableQuantity(28);
        sku.setCategory("KEYBOARD");
        sku.setBrand("SmartMall");
        sku.setUseCases("office,writing");
        sku.setTags("quiet,静音,办公");
        return sku;
    }

    private ProductRecommendationResponse recommendation(long productId, long skuId) {
        return new ProductRecommendationResponse(
                productId, "Mini Keyboard", skuId, "KB-MINI", "White",
                new BigDecimal("269"), 35, "KEYBOARD", "SmartMall", "White",
                "BLUETOOTH", "SCISSOR", "LOW", 85, List.of("Matches history"));
    }

    private AgentOrderDraftResponse draft(long skuId, int quantity) {
        return new AgentOrderDraftResponse(
                "a".repeat(32), "conversation-123", 4L, skuId,
                "Keyboard", "Quiet", quantity, new BigDecimal("329"),
                new BigDecimal("329").multiply(BigDecimal.valueOf(quantity)), 28,
                "WAITING_CONFIRMATION", 1, Instant.now().plusSeconds(600), null);
    }
}
