package com.smartmall.agent;

import com.smartmall.agent.tool.AgentToolResult;
import com.smartmall.agent.tool.ShoppingAgentTools;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.inventory.dto.InventoryResponse;
import com.smartmall.inventory.service.InventoryService;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.dto.SkuResponse;
import com.smartmall.product.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShoppingAgentToolsTest {

    private ProductService productService;
    private InventoryService inventoryService;
    private ShoppingAgentTools tools;

    @BeforeEach
    void setUp() {
        productService = mock(ProductService.class);
        inventoryService = mock(InventoryService.class);
        tools = new ShoppingAgentTools(productService, inventoryService);
    }

    @Test
    void shouldSearchOnlyOnSaleProductsThroughExistingService() {
        List<ProductSummaryResponse> products = List.of(
                new ProductSummaryResponse(1L, "SmartMall Mechanical Keyboard", "Hot-swappable"));
        when(productService.findProducts("keyboard")).thenReturn(products);

        AgentToolResult<List<ProductSummaryResponse>> result = tools.searchProducts("keyboard");

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(products);
        assertThat(result.message()).contains("1");
        verify(productService).findProducts("keyboard");
    }

    @Test
    void shouldReturnProductDetailWithActiveSkus() {
        ProductDetailResponse detail = new ProductDetailResponse(
                1L,
                "SmartMall Mechanical Keyboard",
                "Hot-swappable",
                "A compact keyboard",
                List.of(new SkuResponse(1L, "KB-87-BROWN", "87-key / Brown Switch", new BigDecimal("399.00"))));
        when(productService.findProduct(1L)).thenReturn(detail);

        AgentToolResult<ProductDetailResponse> result = tools.getProductDetail(1L);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(detail);
        verify(productService).findProduct(1L);
    }

    @Test
    void shouldReturnStructuredNotFoundResultInsteadOfEncouragingHallucination() {
        when(productService.findProduct(999L)).thenThrow(
                new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product 999 was not found"));

        AgentToolResult<ProductDetailResponse> result = tools.getProductDetail(999L);

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("PRODUCT_NOT_FOUND");
        assertThat(result.data()).isNull();
    }

    @Test
    void shouldReadLiveInventoryThroughExistingService() {
        InventoryResponse inventory = new InventoryResponse(1L, 25, LocalDateTime.now());
        when(inventoryService.getBySkuId(1L)).thenReturn(inventory);

        AgentToolResult<InventoryResponse> result = tools.getInventory(1L);

        assertThat(result.success()).isTrue();
        assertThat(result.data()).isEqualTo(inventory);
        verify(inventoryService).getBySkuId(1L);
    }

    @Test
    void shouldReturnStructuredInventoryNotFoundResult() {
        when(inventoryService.getBySkuId(999L)).thenThrow(
                new ResourceNotFoundException("INVENTORY_NOT_FOUND", "Inventory was not found"));

        AgentToolResult<InventoryResponse> result = tools.getInventory(999L);

        assertThat(result.success()).isFalse();
        assertThat(result.code()).isEqualTo("INVENTORY_NOT_FOUND");
        assertThat(result.data()).isNull();
    }
}
