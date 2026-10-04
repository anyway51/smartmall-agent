package com.smartmall.order;

import com.smartmall.order.dto.CreateOrderRequest;
import com.smartmall.order.dto.OrderItemRequest;
import com.smartmall.order.idempotency.OrderRequestHasher;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrderRequestHasherTest {

    private final OrderRequestHasher hasher = new OrderRequestHasher();

    @Test
    void shouldProduceSameHashWhenItemOrderChanges() {
        CreateOrderRequest first = new CreateOrderRequest(List.of(
                new OrderItemRequest(1L, 2),
                new OrderItemRequest(3L, 1)));
        CreateOrderRequest reordered = new CreateOrderRequest(List.of(
                new OrderItemRequest(3L, 1),
                new OrderItemRequest(1L, 2)));

        assertThat(hasher.hash(first)).isEqualTo(hasher.hash(reordered));
    }

    @Test
    void shouldProduceDifferentHashWhenBusinessPayloadChanges() {
        CreateOrderRequest first = new CreateOrderRequest(List.of(new OrderItemRequest(1L, 1)));
        CreateOrderRequest changed = new CreateOrderRequest(List.of(new OrderItemRequest(1L, 2)));

        assertThat(hasher.hash(first)).isNotEqualTo(hasher.hash(changed));
    }
}
