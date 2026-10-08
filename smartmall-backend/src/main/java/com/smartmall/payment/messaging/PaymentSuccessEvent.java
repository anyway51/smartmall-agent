package com.smartmall.payment.messaging;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentSuccessEvent(
        String eventId,
        long paymentId,
        long orderId,
        BigDecimal paidAmount,
        LocalDateTime paidAt) {
}
