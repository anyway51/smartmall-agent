package com.smartmall.payment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.order.mapper.OrderMapper;
import com.smartmall.order.model.CustomerOrder;
import com.smartmall.payment.mapper.PaymentMapper;
import com.smartmall.payment.messaging.PaymentSuccessEvent;
import com.smartmall.payment.model.Payment;
import com.smartmall.payment.outbox.PaymentOutboxEvent;
import com.smartmall.payment.outbox.PaymentOutboxMapper;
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
    private final PaymentOutboxMapper outboxMapper;
    private final ObjectMapper objectMapper;

    public PaymentTransactionService(
            OrderMapper orderMapper,
            PaymentMapper paymentMapper,
            PaymentOutboxMapper outboxMapper,
            ObjectMapper objectMapper) {
        this.orderMapper = orderMapper;
        this.paymentMapper = paymentMapper;
        this.outboxMapper = outboxMapper;
        this.objectMapper = objectMapper;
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
        insertOutboxEvent(persisted);
        return new PaymentTransactionResult(persisted, true);
    }

    private void insertOutboxEvent(Payment payment) {
        PaymentSuccessEvent event = new PaymentSuccessEvent(
                UUID.randomUUID().toString(),
                payment.getId(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getPaidAt());
        PaymentOutboxEvent outboxEvent = new PaymentOutboxEvent();
        outboxEvent.setEventId(event.eventId());
        outboxEvent.setAggregateType("PAYMENT");
        outboxEvent.setAggregateId(payment.getId());
        outboxEvent.setEventType("PAYMENT_SUCCESS");
        outboxEvent.setPayload(toJson(event));
        outboxEvent.setStatus("PENDING");
        outboxEvent.setAttempts(0);
        outboxEvent.setNextAttemptAt(LocalDateTime.now());
        if (outboxMapper.insert(outboxEvent) != 1) {
            throw new IllegalStateException("Payment outbox event was not inserted");
        }
    }

    private String toJson(PaymentSuccessEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize payment outbox event", exception);
        }
    }

    private String newPaymentNo(LocalDateTime paidAt) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return "PM" + paidAt.format(PAYMENT_NO_TIME) + suffix;
    }
}
