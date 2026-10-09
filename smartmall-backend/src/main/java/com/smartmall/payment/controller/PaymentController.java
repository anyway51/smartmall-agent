package com.smartmall.payment.controller;

import com.smartmall.common.api.ApiResponse;
import com.smartmall.payment.dto.PaymentCreationResult;
import com.smartmall.payment.dto.PaymentResponse;
import com.smartmall.payment.service.PaymentService;
import com.smartmall.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/orders/{orderId}/payments")
@Tag(name = "Payments", description = "Simulated payment APIs")
@SecurityRequirement(name = "bearerAuth")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @Operation(summary = "Simulate a successful payment and record its outbox event")
    public ResponseEntity<ApiResponse<PaymentResponse>> pay(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable @Min(1) long orderId) {
        PaymentCreationResult result = paymentService.pay(user.userId(), orderId);
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(ApiResponse.success(result.payment()));
    }

    @GetMapping
    @Operation(summary = "Get the payment for an order")
    public ApiResponse<PaymentResponse> getByOrderId(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable @Min(1) long orderId) {
        return ApiResponse.success(paymentService.getByOrderId(user.userId(), orderId));
    }
}
