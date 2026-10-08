package com.smartmall.payment.service;

import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.order.mapper.OrderMapper;
import com.smartmall.payment.dto.PaymentCreationResult;
import com.smartmall.payment.dto.PaymentResponse;
import com.smartmall.payment.mapper.PaymentMapper;
import com.smartmall.payment.messaging.PaymentEventPublisher;
import com.smartmall.payment.model.Payment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    private final PaymentTransactionService transactionService;
    private final PaymentEventPublisher eventPublisher;
    private final PaymentMapper paymentMapper;
    private final OrderMapper orderMapper;

    public PaymentService(
            PaymentTransactionService transactionService,
            PaymentEventPublisher eventPublisher,
            PaymentMapper paymentMapper,
            OrderMapper orderMapper) {
        this.transactionService = transactionService;
        this.eventPublisher = eventPublisher;
        this.paymentMapper = paymentMapper;
        this.orderMapper = orderMapper;
    }

    public PaymentCreationResult pay(long userId, long orderId) {
        PaymentTransactionResult result;
        try {
            result = transactionService.createSuccessfulPayment(userId, orderId);
        } catch (DuplicateKeyException exception) {
            Payment existing = paymentMapper.findByOrderIdAndUserId(orderId, userId)
                    .orElseThrow(() -> exception);
            result = new PaymentTransactionResult(existing, false);
        }

        if (result.created()) {
            eventPublisher.publishSuccess(result.payment());
        }
        return new PaymentCreationResult(toResponse(result.payment()), !result.created());
    }

    public PaymentResponse getByOrderId(long userId, long orderId) {
        orderMapper.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));
        Payment payment = paymentMapper.findByOrderIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Payment not found"));
        return toResponse(payment);
    }

    private PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getPaymentNo(),
                payment.getOrderId(),
                payment.getStatus(),
                payment.getAmount(),
                payment.getPaidAt(),
                payment.getCreatedAt());
    }
}
