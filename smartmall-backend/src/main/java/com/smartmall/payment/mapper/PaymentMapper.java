package com.smartmall.payment.mapper;

import com.smartmall.payment.model.Payment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface PaymentMapper {

    int insert(Payment payment);

    Optional<Payment> findById(@Param("id") long id);

    Optional<Payment> findByOrderId(@Param("orderId") long orderId);

    Optional<Payment> findByOrderIdAndUserId(
            @Param("orderId") long orderId,
            @Param("userId") long userId);

    int insertConsumedMessage(
            @Param("eventId") String eventId,
            @Param("eventType") String eventType,
            @Param("paymentId") long paymentId,
            @Param("orderId") long orderId);
}
