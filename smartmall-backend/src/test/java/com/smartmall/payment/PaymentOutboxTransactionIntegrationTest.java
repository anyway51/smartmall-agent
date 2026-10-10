package com.smartmall.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.payment.outbox.PaymentOutboxEvent;
import com.smartmall.payment.outbox.PaymentOutboxMapper;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentOutboxTransactionIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private PaymentOutboxMapper outboxMapper;

    @BeforeEach
    void resetInventory() {
        jdbcTemplate.update("UPDATE inventory SET available_quantity = 20 WHERE sku_id = 1");
    }

    @Test
    void shouldRollbackPaymentWhenOutboxInsertFails() throws Exception {
        String token = registerAndGetToken();
        long orderId = createOrder(token);
        when(outboxMapper.insert(any(PaymentOutboxEvent.class)))
                .thenThrow(new DataIntegrityViolationException("simulated outbox failure"));

        assertThatThrownBy(() -> mockMvc.perform(post(
                        "/api/v1/orders/{orderId}/payments", orderId)
                        .header("Authorization", "Bearer " + token)))
                .isInstanceOf(ServletException.class)
                .hasRootCauseInstanceOf(DataIntegrityViolationException.class);

        Integer paymentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment WHERE order_id = ?", Integer.class, orderId);
        String orderStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM customer_order WHERE id = ?", String.class, orderId);
        assertThat(paymentCount).isZero();
        assertThat(orderStatus).isEqualTo("PENDING_PAYMENT");
    }

    private long createOrder(String token) throws Exception {
        String response = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("skuId", 1, "quantity", 1))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private String registerAndGetToken() throws Exception {
        String username = "outboxrollback" + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 10);
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", "Password123",
                                "displayName", "Outbox Rollback Tester"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("accessToken").asText();
    }
}
