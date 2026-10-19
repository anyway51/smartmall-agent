package com.smartmall.agent.order;

import com.smartmall.agent.config.AgentOrderDraftProperties;
import com.smartmall.agent.dto.AgentOrderDraftConfirmationResponse;
import com.smartmall.agent.dto.AgentOrderDraftResponse;
import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.inventory.model.Inventory;
import com.smartmall.inventory.service.InventoryService;
import com.smartmall.order.dto.CreateOrderRequest;
import com.smartmall.order.dto.OrderCreationResult;
import com.smartmall.order.dto.OrderItemRequest;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.service.OrderService;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.PurchasableSku;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AgentOrderDraftService {

    private final AgentOrderDraftProperties properties;
    private final AgentOrderDraftMemoryService memoryService;
    private final ProductMapper productMapper;
    private final InventoryService inventoryService;
    private final OrderService orderService;

    public AgentOrderDraftService(
            AgentOrderDraftProperties properties,
            AgentOrderDraftMemoryService memoryService,
            ProductMapper productMapper,
            InventoryService inventoryService,
            OrderService orderService) {
        this.properties = properties;
        this.memoryService = memoryService;
        this.productMapper = productMapper;
        this.inventoryService = inventoryService;
        this.orderService = orderService;
    }

    public AgentOrderDraftResponse prepare(
            long userId,
            String conversationId,
            long skuId,
            int quantity) {
        validateQuantity(quantity);
        PurchasableSku sku = requireSku(skuId);
        Inventory inventory = inventoryService.requireInventory(skuId);
        requireStock(skuId, quantity, inventory.getAvailableQuantity());

        Instant now = Instant.now();
        String draftId = UUID.randomUUID().toString().replace("-", "");
        int version = 1;
        AgentOrderDraft draft = new AgentOrderDraft(
                draftId,
                userId,
                conversationId,
                sku.getProductId(),
                sku.getSkuId(),
                sku.getProductName(),
                sku.getSkuName(),
                quantity,
                sku.getPrice(),
                sku.getPrice().multiply(BigDecimal.valueOf(quantity)),
                inventory.getAvailableQuantity(),
                AgentOrderDraftStatus.WAITING_CONFIRMATION,
                version,
                idempotencyKey(draftId, version),
                null,
                now,
                now,
                now.plus(properties.getTtl()));
        memoryService.save(draft);
        return toResponse(draft);
    }

    public AgentOrderDraftResponse get(long userId, String conversationId, String draftId) {
        return toResponse(memoryService.load(userId, conversationId, draftId));
    }

    public AgentOrderDraftConfirmationResponse confirm(
            long userId,
            String conversationId,
            String draftId) {
        AgentOrderDraft draft = memoryService.load(userId, conversationId, draftId);
        if (draft.status() == AgentOrderDraftStatus.EXECUTED) {
            OrderResponse order = orderService.getById(userId, draft.orderId());
            return completed("ORDER_ALREADY_CREATED", "This draft already created the returned order.", draft, order);
        }
        if (draft.status() == AgentOrderDraftStatus.PROCESSING) {
            OrderResponse recovered = orderService.findByIdempotencyKey(userId, draft.idempotencyKey()).orElse(null);
            if (recovered != null) {
                AgentOrderDraft executed = draft.executed(recovered.id(), Instant.now());
                memoryService.save(executed);
                return completed("ORDER_ALREADY_CREATED", "Recovered the order previously created by this draft.", executed, recovered);
            }
        }

        PurchasableSku currentSku = requireSku(draft.skuId());
        Inventory inventory = inventoryService.requireInventory(draft.skuId());
        requireStock(draft.skuId(), draft.quantity(), inventory.getAvailableQuantity());

        if (draft.unitPrice().compareTo(currentSku.getPrice()) != 0) {
            int newVersion = draft.version() + 1;
            Instant now = Instant.now();
            AgentOrderDraft refreshed = draft.refreshed(
                    currentSku.getProductName(),
                    currentSku.getSkuName(),
                    currentSku.getPrice(),
                    inventory.getAvailableQuantity(),
                    newVersion,
                    idempotencyKey(draft.draftId(), newVersion),
                    now,
                    now.plus(properties.getTtl()));
            memoryService.save(refreshed);
            return new AgentOrderDraftConfirmationResponse(
                    "RECONFIRMATION_REQUIRED",
                    "The price changed. Review the refreshed draft and confirm it again.",
                    toResponse(refreshed),
                    null);
        }

        AgentOrderDraft processing = draft.processing(Instant.now());
        memoryService.save(processing);
        OrderCreationResult result;
        try {
            result = orderService.create(
                    userId,
                    processing.idempotencyKey(),
                    new CreateOrderRequest(List.of(
                            new OrderItemRequest(
                                    processing.skuId(),
                                    processing.quantity(),
                                    processing.unitPrice()))));
        } catch (BusinessException exception) {
            if ("ORDER_PRICE_CHANGED".equals(exception.getCode())) {
                AgentOrderDraft refreshed = refreshPrice(processing);
                return new AgentOrderDraftConfirmationResponse(
                        "RECONFIRMATION_REQUIRED",
                        "The price changed while the order was being created. Review the refreshed draft and confirm it again.",
                        toResponse(refreshed),
                        null);
            }
            restoreWaiting(processing);
            throw exception;
        } catch (RuntimeException exception) {
            restoreWaiting(processing);
            throw exception;
        }

        AgentOrderDraft executed = processing.executed(result.order().id(), Instant.now());
        memoryService.save(executed);
        return completed(
                result.replayed() ? "ORDER_ALREADY_CREATED" : "ORDER_CREATED",
                "The order was created and is awaiting payment. Payment still requires a separate user action.",
                executed,
                result.order());
    }

    private AgentOrderDraftConfirmationResponse completed(
            String outcome,
            String message,
            AgentOrderDraft draft,
            OrderResponse order) {
        return new AgentOrderDraftConfirmationResponse(outcome, message, toResponse(draft), order);
    }

    private PurchasableSku requireSku(long skuId) {
        return productMapper.findPurchasableSkuById(skuId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU_NOT_FOUND",
                        "Purchasable SKU was not found"));
    }

    private void validateQuantity(int quantity) {
        if (quantity < 1 || quantity > properties.getMaxQuantity()) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ORDER_QUANTITY",
                    "Quantity must be between 1 and " + properties.getMaxQuantity());
        }
    }

    private void requireStock(long skuId, int quantity, int availableQuantity) {
        if (availableQuantity < quantity) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INSUFFICIENT_STOCK",
                    "Insufficient stock for SKU " + skuId);
        }
    }

    private AgentOrderDraft refreshPrice(AgentOrderDraft draft) {
        PurchasableSku currentSku = requireSku(draft.skuId());
        Inventory inventory = inventoryService.requireInventory(draft.skuId());
        requireStock(draft.skuId(), draft.quantity(), inventory.getAvailableQuantity());
        int newVersion = draft.version() + 1;
        Instant now = Instant.now();
        AgentOrderDraft refreshed = draft.refreshed(
                currentSku.getProductName(),
                currentSku.getSkuName(),
                currentSku.getPrice(),
                inventory.getAvailableQuantity(),
                newVersion,
                idempotencyKey(draft.draftId(), newVersion),
                now,
                now.plus(properties.getTtl()));
        memoryService.save(refreshed);
        return refreshed;
    }

    private void restoreWaiting(AgentOrderDraft draft) {
        try {
            memoryService.save(draft.waiting(Instant.now()));
        } catch (RuntimeException ignored) {
            // Preserve the original business failure. A retry can recover through the stable idempotency key.
        }
    }

    private String idempotencyKey(String draftId, int version) {
        return "agent-order-draft:" + draftId + ":v" + version;
    }

    private AgentOrderDraftResponse toResponse(AgentOrderDraft draft) {
        return new AgentOrderDraftResponse(
                draft.draftId(),
                draft.conversationId(),
                draft.productId(),
                draft.skuId(),
                draft.productName(),
                draft.skuName(),
                draft.quantity(),
                draft.unitPrice(),
                draft.totalAmount(),
                draft.availableQuantity(),
                draft.status().name(),
                draft.version(),
                draft.expiresAt(),
                draft.orderId());
    }
}
