package com.smartmall.inventory.service;

import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.inventory.dto.InventoryResponse;
import com.smartmall.inventory.mapper.InventoryMapper;
import com.smartmall.inventory.model.Inventory;
import org.springframework.stereotype.Service;

@Service
public class InventoryService {

    private final InventoryMapper inventoryMapper;

    public InventoryService(InventoryMapper inventoryMapper) {
        this.inventoryMapper = inventoryMapper;
    }

    public InventoryResponse getBySkuId(long skuId) {
        return toResponse(requireInventory(skuId));
    }

    public Inventory requireInventory(long skuId) {
        return inventoryMapper.findBySkuId(skuId)
                .orElseThrow(() -> new ResourceNotFoundException("INVENTORY_NOT_FOUND", "Inventory was not found"));
    }

    public boolean deductIfAvailable(long skuId, int quantity) {
        return inventoryMapper.deductIfAvailable(skuId, quantity) == 1;
    }

    private static InventoryResponse toResponse(Inventory inventory) {
        return new InventoryResponse(inventory.getSkuId(), inventory.getAvailableQuantity(), inventory.getUpdatedAt());
    }
}
