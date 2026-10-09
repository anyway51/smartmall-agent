package com.smartmall.payment.messaging;

public class PaymentMessagePublishException extends RuntimeException {

    public PaymentMessagePublishException(String message) {
        super(message);
    }

    public PaymentMessagePublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
