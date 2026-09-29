package com.smartmall.inventory.controller;

import com.smartmall.common.api.ApiResponse;
import com.smartmall.inventory.dto.InventoryResponse;
import com.smartmall.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory", description = "SKU inventory query APIs")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/skus/{skuId}")
    public ApiResponse<InventoryResponse> getInventory(@PathVariable @Min(1) long skuId) {
        return ApiResponse.success(inventoryService.getBySkuId(skuId));
    }
}
