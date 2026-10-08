package com.smartmall.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
        long id,
        String paymentNo,
        long orderId,
        String status,
        BigDecimal amount,
        LocalDateTime paidAt,
        LocalDateTime createdAt) {
}
