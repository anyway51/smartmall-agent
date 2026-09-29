package com.smartmall.order.controller;

import com.smartmall.common.api.ApiResponse;
import com.smartmall.order.dto.CreateOrderRequest;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.service.OrderService;
import com.smartmall.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders", description = "Authenticated order APIs")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<OrderResponse>> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(orderService.create(user.userId(), request)));
    }

    @GetMapping
    public ApiResponse<List<OrderResponse>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.success(orderService.list(user.userId()));
    }

    @GetMapping("/{orderId}")
    public ApiResponse<OrderResponse> getById(@AuthenticationPrincipal AuthenticatedUser user,
                                              @PathVariable @Min(1) long orderId) {
        return ApiResponse.success(orderService.getById(user.userId(), orderId));
    }
}
