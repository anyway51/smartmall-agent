package com.smartmall.order.service;

import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.order.dto.CreateOrderRequest;
import com.smartmall.order.dto.OrderCreationResult;
import com.smartmall.order.dto.OrderItemResponse;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.idempotency.OrderIdempotencyDecision;
import com.smartmall.order.idempotency.OrderIdempotencyProperties;
import com.smartmall.order.idempotency.OrderIdempotencyService;
import com.smartmall.order.idempotency.OrderRequestHasher;
import com.smartmall.order.mapper.OrderMapper;
import com.smartmall.order.model.CustomerOrder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
public class OrderService {

    private final OrderMapper orderMapper;
    private final OrderTransactionService orderTransactionService;
    private final OrderIdempotencyService idempotencyService;
    private final OrderIdempotencyProperties idempotencyProperties;
    private final OrderRequestHasher requestHasher;

    public OrderService(
            OrderMapper orderMapper,
            OrderTransactionService orderTransactionService,
            OrderIdempotencyService idempotencyService,
            OrderIdempotencyProperties idempotencyProperties,
            OrderRequestHasher requestHasher) {
        this.orderMapper = orderMapper;
        this.orderTransactionService = orderTransactionService;
        this.idempotencyService = idempotencyService;
        this.idempotencyProperties = idempotencyProperties;
        this.requestHasher = requestHasher;
    }

    public OrderCreationResult create(
            long userId,
            String idempotencyKey,
            CreateOrderRequest request) {
        String requestHash = requestHasher.hash(request);
        Optional<OrderCreationResult> stored = findStoredResult(userId, idempotencyKey, requestHash);
        if (stored.isPresent()) {
            return stored.get();
        }

        OrderIdempotencyDecision reservation = idempotencyService.begin(
                userId, idempotencyKey, requestHash);
        return switch (reservation.status()) {
            case CONFLICT -> throw keyReused();
            case COMPLETED -> new OrderCreationResult(
                    getById(userId, reservation.orderId()), true);
            case PROCESSING -> awaitResult(userId, idempotencyKey, requestHash, request);
            case ACQUIRED, BYPASS -> createReserved(
                    userId, idempotencyKey, requestHash, request, reservation);
            case ABSENT -> create(userId, idempotencyKey, request);
        };
    }

    public List<OrderResponse> list(long userId) {
        return orderMapper.findByUserId(userId).stream().map(this::toResponse).toList();
    }

    public OrderResponse getById(long userId, long orderId) {
        CustomerOrder order = orderMapper.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order was not found"));
        return toResponse(order);
    }

    public Optional<OrderResponse> findByIdempotencyKey(long userId, String idempotencyKey) {
        return orderMapper.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .map(this::toResponse);
    }

    private OrderCreationResult createReserved(
            long userId,
            String idempotencyKey,
            String requestHash,
            CreateOrderRequest request,
            OrderIdempotencyDecision reservation) {
        try {
            long orderId = orderTransactionService.create(
                    userId, idempotencyKey, requestHash, request);
            idempotencyService.complete(reservation, orderId);
            return new OrderCreationResult(getById(userId, orderId), false);
        } catch (DuplicateKeyException exception) {
            idempotencyService.release(reservation);
            return findStoredResult(userId, idempotencyKey, requestHash)
                    .orElseThrow(() -> exception);
        } catch (RuntimeException exception) {
            idempotencyService.release(reservation);
            throw exception;
        }
    }

    private OrderCreationResult awaitResult(
            long userId,
            String idempotencyKey,
            String requestHash,
            CreateOrderRequest request) {
        long deadline = System.nanoTime() + idempotencyProperties.getWaitTimeout().toNanos();
        while (System.nanoTime() < deadline) {
            Optional<OrderCreationResult> stored = findStoredResult(userId, idempotencyKey, requestHash);
            if (stored.isPresent()) {
                return stored.get();
            }

            OrderIdempotencyDecision state = idempotencyService.inspect(
                    userId, idempotencyKey, requestHash);
            if (state.status() == OrderIdempotencyDecision.Status.CONFLICT) {
                throw keyReused();
            }
            if (state.status() == OrderIdempotencyDecision.Status.COMPLETED) {
                return new OrderCreationResult(getById(userId, state.orderId()), true);
            }
            if (state.status() == OrderIdempotencyDecision.Status.ABSENT
                    || state.status() == OrderIdempotencyDecision.Status.BYPASS) {
                return create(userId, idempotencyKey, request);
            }
            try {
                TimeUnit.MILLISECONDS.sleep(idempotencyProperties.getPollInterval().toMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new BusinessException(
                HttpStatus.CONFLICT,
                "ORDER_REQUEST_IN_PROGRESS",
                "An order with this Idempotency-Key is still being processed; retry later");
    }

    private Optional<OrderCreationResult> findStoredResult(
            long userId,
            String idempotencyKey,
            String requestHash) {
        return orderMapper.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .map(order -> {
                    if (!requestHash.equals(order.getRequestHash())) {
                        throw keyReused();
                    }
                    return new OrderCreationResult(toResponse(order), true);
                });
    }

    private BusinessException keyReused() {
        return new BusinessException(
                HttpStatus.CONFLICT,
                "IDEMPOTENCY_KEY_REUSED",
                "The Idempotency-Key was already used for a different order request");
    }

    private OrderResponse toResponse(CustomerOrder order) {
        List<OrderItemResponse> items = orderMapper.findItemsByOrderId(order.getId()).stream()
                .map(item -> new OrderItemResponse(item.getSkuId(), item.getProductId(), item.getProductName(),
                        item.getSkuName(), item.getUnitPrice(), item.getQuantity(), item.getLineAmount()))
                .toList();
        return new OrderResponse(order.getId(), order.getOrderNo(), order.getStatus(), order.getTotalAmount(),
                order.getCreatedAt(), items);
    }
}
