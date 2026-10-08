package com.smartmall.payment.service;

import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.order.mapper.OrderMapper;
import com.smartmall.order.model.CustomerOrder;
import com.smartmall.payment.mapper.PaymentMapper;
import com.smartmall.payment.model.Payment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
public class PaymentTransactionService {

    private static final DateTimeFormatter PAYMENT_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderMapper orderMapper;
    private final PaymentMapper paymentMapper;

    public PaymentTransactionService(OrderMapper orderMapper, PaymentMapper paymentMapper) {
        this.orderMapper = orderMapper;
        this.paymentMapper = paymentMapper;
    }

    @Transactional
    public PaymentTransactionResult createSuccessfulPayment(long userId, long orderId) {
        CustomerOrder order = orderMapper.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        Payment existing = paymentMapper.findByOrderId(orderId).orElse(null);
        if (existing != null) {
            return new PaymentTransactionResult(existing, false);
        }
        if (!"PENDING_PAYMENT".equals(order.getStatus())) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "ORDER_NOT_PAYABLE",
                    "Only a pending-payment order can be paid");
        }

        LocalDateTime paidAt = LocalDateTime.now();
        Payment payment = new Payment();
        payment.setPaymentNo(newPaymentNo(paidAt));
        payment.setOrderId(order.getId());
        payment.setUserId(userId);
        payment.setStatus("SUCCESS");
        payment.setAmount(order.getTotalAmount());
        payment.setPaidAt(paidAt);
        paymentMapper.insert(payment);
        Payment persisted = paymentMapper.findById(payment.getId())
                .orElseThrow(() -> new IllegalStateException("Created payment could not be reloaded"));
        return new PaymentTransactionResult(persisted, true);
    }

    private String newPaymentNo(LocalDateTime paidAt) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return "PM" + paidAt.format(PAYMENT_NO_TIME) + suffix;
    }
}
