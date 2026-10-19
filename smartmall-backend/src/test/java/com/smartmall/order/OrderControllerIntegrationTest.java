package com.smartmall.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetInventory() {
        jdbcTemplate.update("UPDATE inventory SET available_quantity = 20 WHERE sku_id = 1");
        jdbcTemplate.update("UPDATE inventory SET available_quantity = 10 WHERE sku_id = 2");
        jdbcTemplate.update("UPDATE inventory SET available_quantity = 5 WHERE sku_id = 3");
    }

    @Test
    void shouldCreateOrderUsingDatabasePriceAndDeductInventory() throws Exception {
        String token = registerAndGetToken("buyer");
        String orderJson = objectMapper.writeValueAsString(Map.of("items", List.of(
                Map.of("skuId", 1, "quantity", 2),
                Map.of("skuId", 3, "quantity", 1))));

        String response = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(orderJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.totalAmount").value(1497.00))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value(399.00))
                .andReturn().getResponse().getContentAsString();

        JsonNode order = objectMapper.readTree(response).path("data");
        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT available_quantity FROM inventory WHERE sku_id = 1", Integer.class);
        Integer statusLogs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_status_log WHERE order_id = ?", Integer.class, order.path("id").asLong());
        org.assertj.core.api.Assertions.assertThat(remaining).isEqualTo(18);
        org.assertj.core.api.Assertions.assertThat(statusLogs).isEqualTo(1);
    }

    @Test
    void shouldRollbackWholeOrderWhenOneSkuHasInsufficientStock() throws Exception {
        String username = uniqueUsername("rollback");
        String token = registerWithUsername(username);
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE username = ?", Long.class, username);
        Integer ordersBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customer_order WHERE user_id = ?", Integer.class, userId);
        String orderJson = objectMapper.writeValueAsString(Map.of("items", List.of(
                Map.of("skuId", 1, "quantity", 2),
                Map.of("skuId", 3, "quantity", 6))));

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(orderJson))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        Integer skuOneRemaining = jdbcTemplate.queryForObject(
                "SELECT available_quantity FROM inventory WHERE sku_id = 1", Integer.class);
        Integer ordersAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customer_order WHERE user_id = ?", Integer.class, userId);
        org.assertj.core.api.Assertions.assertThat(skuOneRemaining).isEqualTo(20);
        org.assertj.core.api.Assertions.assertThat(ordersAfter).isEqualTo(ordersBefore);
    }

    @Test
    void shouldListAndReadOnlyOwnOrders() throws Exception {
        String ownerToken = registerAndGetToken("owner");
        String otherToken = registerAndGetToken("other");
        String createResponse = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + ownerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("items", List.of(
                                Map.of("skuId", 2, "quantity", 1))))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long orderId = objectMapper.readTree(createResponse).path("data").path("id").asLong();

        mockMvc.perform(get("/api/v1/orders").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(orderId));
        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void shouldExposeInventoryAndProtectOrderCreation() throws Exception {
        mockMvc.perform(get("/api/v1/inventory/skus/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQuantity").value(20));
        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .content("{\"items\":[{\"skuId\":1,\"quantity\":1}]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReplaySameOrderAndRejectChangedPayloadForSameIdempotencyKey() throws Exception {
        String username = uniqueUsername("idempotent");
        String token = registerWithUsername(username);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE username = ?", Long.class, username);
        String key = UUID.randomUUID().toString();
        String firstBody = objectMapper.writeValueAsString(Map.of(
                "items", List.of(Map.of("skuId", 1, "quantity", 1))));

        String first = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long orderId = objectMapper.readTree(first).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId));

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("skuId", 1, "quantity", 2))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        Integer orderCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customer_order WHERE user_id = ? AND idempotency_key = ?",
                Integer.class,
                userId,
                key);
        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT available_quantity FROM inventory WHERE sku_id = 1", Integer.class);
        org.assertj.core.api.Assertions.assertThat(orderCount).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(remaining).isEqualTo(19);
    }

    @Test
    void shouldRequireIdempotencyKeyForOrderCreation() throws Exception {
        String token = registerAndGetToken("missingkey");

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"skuId\":1,\"quantity\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void shouldRejectChangedPriceBeforeCreatingOrderOrDeductingInventory() throws Exception {
        String username = uniqueUsername("pricecheck");
        String token = registerWithUsername(username);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE username = ?", Long.class, username);
        Integer ordersBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customer_order WHERE user_id = ?", Integer.class, userId);

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of(
                                        "skuId", 1,
                                        "quantity", 1,
                                        "expectedUnitPrice", 1.00))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_PRICE_CHANGED"));

        Integer ordersAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customer_order WHERE user_id = ?", Integer.class, userId);
        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT available_quantity FROM inventory WHERE sku_id = 1", Integer.class);
        org.assertj.core.api.Assertions.assertThat(ordersAfter).isEqualTo(ordersBefore);
        org.assertj.core.api.Assertions.assertThat(remaining).isEqualTo(20);
    }

    private String registerAndGetToken(String prefix) throws Exception {
        return registerWithUsername(uniqueUsername(prefix));
    }

    private String registerWithUsername(String username) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "password", "Password123", "displayName", "Order Tester"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("accessToken").asText();
    }

    private static String uniqueUsername(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
