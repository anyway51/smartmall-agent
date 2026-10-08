package com.smartmall.payment.service;

import com.smartmall.payment.model.Payment;

record PaymentTransactionResult(Payment payment, boolean created) {
}
