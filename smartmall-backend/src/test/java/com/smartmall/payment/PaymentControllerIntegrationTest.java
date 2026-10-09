package com.smartmall.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.smartmall.payment.messaging.PaymentSuccessConsumer;
import com.smartmall.payment.messaging.PaymentSuccessEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PaymentSuccessConsumer consumer;

    @BeforeEach
    void resetInventory() {
        jdbcTemplate.update("UPDATE inventory SET available_quantity = 20 WHERE sku_id = 1");
    }

    @Test
    void shouldPersistPaymentAndOutboxAtomicallyThenUpdateOrderWhenConsumed() throws Exception {
        String token = registerAndGetToken("payment");
        long orderId = createOrder(token, 2);

        String paymentJson = mockMvc.perform(post("/api/v1/orders/{orderId}/payments", orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.orderId").value(orderId))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.amount").value(798.00))
                .andReturn().getResponse().getContentAsString();

        JsonNode paymentData = objectMapper.readTree(paymentJson).path("data");
        Long paymentId = jdbcTemplate.queryForObject(
                "SELECT id FROM payment WHERE order_id = ?", Long.class, orderId);
        String orderStatusBeforeConsumption = jdbcTemplate.queryForObject(
                "SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
        assertThat(paymentId).isEqualTo(paymentData.path("id").asLong());
        assertThat(orderStatusBeforeConsumption).isEqualTo("PENDING_PAYMENT");

        String outboxPayload = jdbcTemplate.queryForObject(
                "SELECT payload FROM outbox_event WHERE aggregate_id = ?", String.class, paymentId);
        String outboxStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_event WHERE aggregate_id = ?", String.class, paymentId);
        PaymentSuccessEvent event = objectMapper.readValue(outboxPayload, PaymentSuccessEvent.class);
        assertThat(outboxStatus).isEqualTo("PENDING");
        assertThat(event.orderId()).isEqualTo(orderId);
        assertThat(event.paidAmount()).isEqualByComparingTo(new BigDecimal("798.00"));

        Channel channel = mock(Channel.class);
        consumer.consume(event, delivery(1), channel);
        verify(channel).basicAck(1, false);

        consumer.consume(event, delivery(2), channel);
        verify(channel).basicAck(2, false);

        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));
        mockMvc.perform(get("/api/v1/orders/{orderId}/payments", orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(paymentId));

        Integer statusLogCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_status_log WHERE order_id = ?", Integer.class, orderId);
        assertThat(statusLogCount).isEqualTo(2);
        Integer consumedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM consumed_message WHERE event_id = ?", Integer.class, event.eventId());
        assertThat(consumedCount).isEqualTo(1);
    }

    @Test
    void shouldReplayExistingPaymentWithoutPublishingTwice() throws Exception {
        String token = registerAndGetToken("replaypay");
        long orderId = createOrder(token, 1);

        String firstJson = mockMvc.perform(post("/api/v1/orders/{orderId}/payments", orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long paymentId = objectMapper.readTree(firstJson).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/orders/{orderId}/payments", orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(paymentId));

        Integer paymentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment WHERE order_id = ?", Integer.class, orderId);
        assertThat(paymentCount).isEqualTo(1);
        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE aggregate_id = ?", Integer.class, paymentId);
        assertThat(outboxCount).isEqualTo(1);
    }

    @Test
    void shouldNotExposeOrPayAnotherUsersOrder() throws Exception {
        String ownerToken = registerAndGetToken("payowner");
        String otherToken = registerAndGetToken("payother");
        long orderId = createOrder(ownerToken, 1);

        mockMvc.perform(post("/api/v1/orders/{orderId}/payments", orderId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/orders/{orderId}/payments", orderId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    private long createOrder(String token, int quantity) throws Exception {
        String response = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("skuId", 1, "quantity", quantity))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private String registerAndGetToken(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", "Password123",
                                "displayName", "Payment Tester"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("accessToken").asText();
    }

    private Message delivery(long deliveryTag) {
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(deliveryTag);
        return new Message(new byte[0], properties);
    }
}
