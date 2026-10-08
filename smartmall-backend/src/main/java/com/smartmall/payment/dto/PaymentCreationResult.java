package com.smartmall.payment.dto;

public record PaymentCreationResult(PaymentResponse payment, boolean replayed) {
}
