package com.smartmall.order.service;

import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.inventory.model.Inventory;
import com.smartmall.inventory.service.InventoryService;
import com.smartmall.order.dto.CreateOrderRequest;
import com.smartmall.order.dto.OrderItemRequest;
import com.smartmall.order.dto.OrderItemResponse;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.mapper.OrderMapper;
import com.smartmall.order.model.CustomerOrder;
import com.smartmall.order.model.OrderItem;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.PurchasableSku;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderMapper orderMapper;
    private final ProductMapper productMapper;
    private final InventoryService inventoryService;

    public OrderService(OrderMapper orderMapper, ProductMapper productMapper, InventoryService inventoryService) {
        this.orderMapper = orderMapper;
        this.productMapper = productMapper;
        this.inventoryService = inventoryService;
    }

    @Transactional
    public OrderResponse create(long userId, CreateOrderRequest request) {
        rejectDuplicateSkus(request.items());
        List<PreparedItem> preparedItems = request.items().stream().map(this::prepareItem).toList();
        BigDecimal totalAmount = preparedItems.stream()
                .map(PreparedItem::lineAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        CustomerOrder order = new CustomerOrder();
        order.setOrderNo(newOrderNo());
        order.setUserId(userId);
        order.setStatus("PENDING_PAYMENT");
        order.setTotalAmount(totalAmount);
        orderMapper.insertOrder(order);

        for (PreparedItem prepared : preparedItems) {
            if (!inventoryService.deductIfAvailable(prepared.sku().getSkuId(), prepared.quantity())) {
                throw new BusinessException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        "Insufficient stock for SKU " + prepared.sku().getSkuId());
            }
            Inventory remaining = inventoryService.requireInventory(prepared.sku().getSkuId());
            int quantityAfter = remaining.getAvailableQuantity();
            int quantityBefore = quantityAfter + prepared.quantity();
            OrderItem item = toOrderItem(order.getId(), prepared);
            orderMapper.insertItem(item);
            orderMapper.insertInventoryLog(prepared.sku().getSkuId(), order.getId(), -prepared.quantity(),
                    quantityBefore, quantityAfter, "ORDER_DEDUCT");
        }
        orderMapper.insertStatusLog(order.getId(), null, "PENDING_PAYMENT", "Order created");
        return getById(userId, order.getId());
    }

    public List<OrderResponse> list(long userId) {
        return orderMapper.findByUserId(userId).stream().map(this::toResponse).toList();
    }

    public OrderResponse getById(long userId, long orderId) {
        CustomerOrder order = orderMapper.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order was not found"));
        return toResponse(order);
    }

    private PreparedItem prepareItem(OrderItemRequest request) {
        PurchasableSku sku = productMapper.findPurchasableSkuById(request.skuId())
                .orElseThrow(() -> new ResourceNotFoundException("SKU_NOT_FOUND", "Purchasable SKU was not found"));
        inventoryService.requireInventory(request.skuId());
        return new PreparedItem(sku, request.quantity(), sku.getPrice().multiply(BigDecimal.valueOf(request.quantity())));
    }

    private OrderResponse toResponse(CustomerOrder order) {
        List<OrderItemResponse> items = orderMapper.findItemsByOrderId(order.getId()).stream()
                .map(item -> new OrderItemResponse(item.getSkuId(), item.getProductId(), item.getProductName(),
                        item.getSkuName(), item.getUnitPrice(), item.getQuantity(), item.getLineAmount()))
                .toList();
        return new OrderResponse(order.getId(), order.getOrderNo(), order.getStatus(), order.getTotalAmount(),
                order.getCreatedAt(), items);
    }

    private static OrderItem toOrderItem(long orderId, PreparedItem prepared) {
        OrderItem item = new OrderItem();
        item.setOrderId(orderId);
        item.setProductId(prepared.sku().getProductId());
        item.setSkuId(prepared.sku().getSkuId());
        item.setProductName(prepared.sku().getProductName());
        item.setSkuName(prepared.sku().getSkuName());
        item.setUnitPrice(prepared.sku().getPrice());
        item.setQuantity(prepared.quantity());
        item.setLineAmount(prepared.lineAmount());
        return item;
    }

    private static void rejectDuplicateSkus(List<OrderItemRequest> items) {
        Set<Long> skuIds = new HashSet<>();
        if (items.stream().anyMatch(item -> !skuIds.add(item.skuId()))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_SKU", "Each SKU may appear only once");
        }
    }

    private static String newOrderNo() {
        return "SM" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private record PreparedItem(PurchasableSku sku, int quantity, BigDecimal lineAmount) {
    }
}
