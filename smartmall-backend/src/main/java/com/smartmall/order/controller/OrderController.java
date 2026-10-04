package com.smartmall.order.controller;

import com.smartmall.common.api.ApiResponse;
import com.smartmall.order.dto.CreateOrderRequest;
import com.smartmall.order.dto.OrderCreationResult;
import com.smartmall.order.dto.OrderResponse;
import com.smartmall.order.service.OrderService;
import com.smartmall.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestHeader;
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
            @RequestHeader("Idempotency-Key")
            @NotBlank
            @Size(min = 8, max = 100)
            @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._:-]*")
            String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        OrderCreationResult result = orderService.create(user.userId(), idempotencyKey, request);
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .body(ApiResponse.success(result.order()));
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
