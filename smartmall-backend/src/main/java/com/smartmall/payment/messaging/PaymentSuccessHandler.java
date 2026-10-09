package com.smartmall.payment.messaging;

import com.smartmall.order.mapper.OrderMapper;
import com.smartmall.order.model.CustomerOrder;
import com.smartmall.payment.mapper.PaymentMapper;
import com.smartmall.payment.model.Payment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentSuccessHandler {

    private final PaymentMapper paymentMapper;
    private final OrderMapper orderMapper;

    public PaymentSuccessHandler(PaymentMapper paymentMapper, OrderMapper orderMapper) {
        this.paymentMapper = paymentMapper;
        this.orderMapper = orderMapper;
    }

    @Transactional
    public void handle(PaymentSuccessEvent event) {
        paymentMapper.insertConsumedMessage(
                event.eventId(),
                "PAYMENT_SUCCESS",
                event.paymentId(),
                event.orderId());
        Payment payment = paymentMapper.findById(event.paymentId())
                .orElseThrow(() -> new IllegalStateException("Payment does not exist: " + event.paymentId()));
        validateEvent(event, payment);

        CustomerOrder order = orderMapper.findById(event.orderId())
                .orElseThrow(() -> new IllegalStateException("Order does not exist: " + event.orderId()));
        if ("PAID".equals(order.getStatus())) {
            return;
        }
        if (!"PENDING_PAYMENT".equals(order.getStatus())) {
            throw new IllegalStateException("Order cannot accept payment in status: " + order.getStatus());
        }

        int updated = orderMapper.markPaidIfPending(order.getId());
        if (updated == 1) {
            orderMapper.insertStatusLog(
                    order.getId(),
                    "PENDING_PAYMENT",
                    "PAID",
                    "Payment " + payment.getPaymentNo() + " succeeded");
            return;
        }

        CustomerOrder latest = orderMapper.findById(order.getId())
                .orElseThrow(() -> new IllegalStateException("Order disappeared: " + order.getId()));
        if (!"PAID".equals(latest.getStatus())) {
            throw new IllegalStateException("Order payment state changed concurrently");
        }
    }

    private void validateEvent(PaymentSuccessEvent event, Payment payment) {
        if (!"SUCCESS".equals(payment.getStatus())
                || payment.getOrderId() != event.orderId()
                || payment.getAmount().compareTo(event.paidAmount()) != 0) {
            throw new IllegalStateException("Payment success event does not match persisted payment");
        }
    }
}
