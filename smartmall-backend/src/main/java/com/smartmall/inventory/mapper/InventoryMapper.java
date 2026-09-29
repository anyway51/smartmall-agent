package com.smartmall.inventory.mapper;

import com.smartmall.inventory.model.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface InventoryMapper {

    Optional<Inventory> findBySkuId(@Param("skuId") long skuId);

    int deductIfAvailable(@Param("skuId") long skuId, @Param("quantity") int quantity);
}
