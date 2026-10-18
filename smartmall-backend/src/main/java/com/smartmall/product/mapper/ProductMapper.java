package com.smartmall.product.mapper;

import com.smartmall.product.model.Product;
import com.smartmall.product.model.ProductSku;
import com.smartmall.product.model.PurchasableSku;
import com.smartmall.product.model.CatalogSku;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ProductMapper {

    List<Product> findOnSaleProducts(@Param("keyword") String keyword);

    Optional<Product> findOnSaleProductById(@Param("id") long id);

    List<ProductSku> findActiveSkusByProductId(@Param("productId") long productId);

    Optional<PurchasableSku> findPurchasableSkuById(@Param("skuId") long skuId);

    List<CatalogSku> findRecommendationCatalog();

    Optional<CatalogSku> findRecommendationSkuById(@Param("skuId") long skuId);
}
