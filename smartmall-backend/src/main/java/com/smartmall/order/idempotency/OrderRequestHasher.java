package com.smartmall.order.idempotency;

import com.smartmall.order.dto.CreateOrderRequest;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class OrderRequestHasher {

    public String hash(CreateOrderRequest request) {
        String canonical = request.items().stream()
                .sorted((left, right) -> Long.compare(left.skuId(), right.skuId()))
                .map(item -> item.skuId() + ":" + item.quantity())
                .reduce((left, right) -> left + ";" + right)
                .orElse("");
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 must be available", exception);
        }
    }
}
