package com.smartmall.agent.tool;

import com.smartmall.common.exception.BusinessException;
import com.smartmall.inventory.dto.InventoryResponse;
import com.smartmall.inventory.service.InventoryService;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.service.ProductService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ShoppingAgentTools {

    private final ProductService productService;
    private final InventoryService inventoryService;

    public ShoppingAgentTools(ProductService productService, InventoryService inventoryService) {
        this.productService = productService;
        this.inventoryService = inventoryService;
    }

    @Tool(
            name = "search_products",
            description = "Search the live SmartMall catalog for on-sale products. "
                    + "Use an empty keyword to list all on-sale products. This tool is read-only.")
    public AgentToolResult<List<ProductSummaryResponse>> searchProducts(
            @ToolParam(required = false, description = "Optional product name keyword, such as keyboard")
            String keyword) {
        List<ProductSummaryResponse> products = productService.findProducts(keyword);
        String message = products.isEmpty()
                ? "No matching on-sale products were found."
                : "Found " + products.size() + " matching on-sale product(s).";
        return AgentToolResult.success(message, products);
    }

    @Tool(
            name = "get_product_detail",
            description = "Get live details for one on-sale SmartMall product, including its active SKU IDs, "
                    + "SKU names and prices. This tool is read-only.")
    public AgentToolResult<ProductDetailResponse> getProductDetail(
            @ToolParam(description = "The positive SmartMall product ID") long productId) {
        try {
            return AgentToolResult.success(
                    "Product detail loaded from SmartMall.",
                    productService.findProduct(productId));
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }

    @Tool(
            name = "get_inventory",
            description = "Get the live available inventory quantity for one SmartMall SKU. "
                    + "Use a SKU ID returned by get_product_detail. This tool is read-only.")
    public AgentToolResult<InventoryResponse> getInventory(
            @ToolParam(description = "The positive SmartMall SKU ID") long skuId) {
        try {
            return AgentToolResult.success(
                    "Inventory loaded from SmartMall.",
                    inventoryService.getBySkuId(skuId));
        } catch (BusinessException exception) {
            return AgentToolResult.failure(exception.getCode(), exception.getMessage());
        }
    }
}
