package com.smartmall.agent;

import com.smartmall.agent.config.AgentOrderDraftProperties;
import com.smartmall.agent.dto.AgentOrderDraftConfirmationResponse;
import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.agent.order.AgentOrderDraft;
import com.smartmall.agent.order.AgentOrderDraftMemoryService;
import com.smartmall.agent.order.AgentOrderDraftService;
import com.smartmall.agent.order.AgentOrderDraftStatus;
import com.smartmall.inventory.model.Inventory;
import com.smartmall.inventory.service.InventoryService;
import com.smartmall.order.dto.OrderCreationResult;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.service.OrderService;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.PurchasableSku;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentOrderDraftServiceTest {

    private AgentOrderDraftMemoryService memoryService;
    private ProductMapper productMapper;
    private InventoryService inventoryService;
    private OrderService orderService;
    private AgentOrderDraftService service;

    @BeforeEach
    void setUp() {
        AgentOrderDraftProperties properties = new AgentOrderDraftProperties();
        properties.setTtl(Duration.ofMinutes(10));
        memoryService = mock(AgentOrderDraftMemoryService.class);
        productMapper = mock(ProductMapper.class);
        inventoryService = mock(InventoryService.class);
        orderService = mock(OrderService.class);
        service = new AgentOrderDraftService(
                properties, memoryService, productMapper, inventoryService, orderService);
    }

    @Test
    void shouldPrepareAWaitingDraftWithoutCreatingAnOrder() {
        when(productMapper.findPurchasableSkuById(6L)).thenReturn(Optional.of(sku("329.00")));
        when(inventoryService.requireInventory(6L)).thenReturn(inventory(28));

        AgentOrderDraftResponse response = service.prepare(2L, "conversation-123", 6L, 2);

        assertThat(response.status()).isEqualTo("WAITING_CONFIRMATION");
        assertThat(response.totalAmount()).isEqualByComparingTo("658.00");
        assertThat(response.draftId()).matches("[a-f0-9]{32}");
        ArgumentCaptor<AgentOrderDraft> saved = ArgumentCaptor.forClass(AgentOrderDraft.class);
        verify(memoryService).save(saved.capture());
        assertThat(saved.getValue().idempotencyKey())
                .isEqualTo("agent-order-draft:" + response.draftId() + ":v1");
        verify(orderService, never()).create(any(Long.class), any(), any());
    }

    @Test
    void shouldRefreshChangedPriceAndRequireAnotherConfirmation() {
        AgentOrderDraft draft = draft(AgentOrderDraftStatus.WAITING_CONFIRMATION, "329.00", null);
        when(memoryService.load(2L, "conversation-123", draft.draftId())).thenReturn(draft);
        when(productMapper.findPurchasableSkuById(6L)).thenReturn(Optional.of(sku("359.00")));
        when(inventoryService.requireInventory(6L)).thenReturn(inventory(20));

        AgentOrderDraftConfirmationResponse response = service.confirm(2L, "conversation-123", draft.draftId());

        assertThat(response.outcome()).isEqualTo("RECONFIRMATION_REQUIRED");
        assertThat(response.draft().version()).isEqualTo(2);
        assertThat(response.draft().unitPrice()).isEqualByComparingTo("359.00");
        assertThat(response.order()).isNull();
        verify(orderService, never()).create(any(Long.class), any(), any());
    }

    @Test
    void shouldCreatePendingPaymentOrderAndMarkDraftExecuted() {
        AgentOrderDraft draft = draft(AgentOrderDraftStatus.WAITING_CONFIRMATION, "329.00", null);
        when(memoryService.load(2L, "conversation-123", draft.draftId())).thenReturn(draft);
        when(productMapper.findPurchasableSkuById(6L)).thenReturn(Optional.of(sku("329.00")));
        when(inventoryService.requireInventory(6L)).thenReturn(inventory(20));
        OrderResponse order = order(178L);
        when(orderService.create(eq(2L), eq(draft.idempotencyKey()), any()))
                .thenReturn(new OrderCreationResult(order, false));

        AgentOrderDraftConfirmationResponse response = service.confirm(2L, "conversation-123", draft.draftId());

        assertThat(response.outcome()).isEqualTo("ORDER_CREATED");
        assertThat(response.order().id()).isEqualTo(178L);
        ArgumentCaptor<AgentOrderDraft> saves = ArgumentCaptor.forClass(AgentOrderDraft.class);
        verify(memoryService, org.mockito.Mockito.times(2)).save(saves.capture());
        assertThat(saves.getAllValues()).extracting(AgentOrderDraft::status)
                .containsExactly(AgentOrderDraftStatus.PROCESSING, AgentOrderDraftStatus.EXECUTED);
        assertThat(saves.getAllValues().get(1).orderId()).isEqualTo(178L);
    }

    @Test
    void shouldReturnExistingOrderForRepeatedConfirmation() {
        AgentOrderDraft draft = draft(AgentOrderDraftStatus.EXECUTED, "329.00", 178L);
        when(memoryService.load(2L, "conversation-123", draft.draftId())).thenReturn(draft);
        when(orderService.getById(2L, 178L)).thenReturn(order(178L));

        AgentOrderDraftConfirmationResponse response = service.confirm(2L, "conversation-123", draft.draftId());

        assertThat(response.outcome()).isEqualTo("ORDER_ALREADY_CREATED");
        assertThat(response.order().id()).isEqualTo(178L);
        verify(orderService, never()).create(any(Long.class), any(), any());
    }

    private PurchasableSku sku(String price) {
        PurchasableSku sku = new PurchasableSku();
        sku.setSkuId(6L);
        sku.setProductId(4L);
        sku.setProductName("SmartMall Ergo Quiet Keyboard");
        sku.setSkuName("Gray / Scissor");
        sku.setPrice(new BigDecimal(price));
        return sku;
    }

    private Inventory inventory(int available) {
        Inventory inventory = new Inventory();
        inventory.setSkuId(6L);
        inventory.setAvailableQuantity(available);
        return inventory;
    }

    private AgentOrderDraft draft(AgentOrderDraftStatus status, String price, Long orderId) {
        Instant now = Instant.now();
        String draftId = "a".repeat(32);
        return new AgentOrderDraft(
                draftId, 2L, "conversation-123", 4L, 6L,
                "SmartMall Ergo Quiet Keyboard", "Gray / Scissor", 1,
                new BigDecimal(price), new BigDecimal(price), 28, status, 1,
                "agent-order-draft:" + draftId + ":v1", orderId,
                now, now, now.plusSeconds(600));
    }

    private OrderResponse order(long id) {
        return new OrderResponse(
                id, "SM-TEST", "PENDING_PAYMENT", new BigDecimal("329.00"),
                LocalDateTime.now(), List.of());
    }
}
