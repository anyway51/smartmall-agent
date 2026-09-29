package com.smartmall.inventory.dto;

import java.time.LocalDateTime;

public record InventoryResponse(long skuId, int availableQuantity, LocalDateTime updatedAt) {
}
