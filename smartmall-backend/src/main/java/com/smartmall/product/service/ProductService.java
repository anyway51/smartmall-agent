package com.smartmall.product.service;

import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.product.cache.ProductCacheLookup;
import com.smartmall.product.cache.ProductCacheService;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.dto.SkuResponse;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.Product;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductMapper productMapper;
    private final ProductCacheService productCacheService;

    public ProductService(ProductMapper productMapper, ProductCacheService productCacheService) {
        this.productMapper = productMapper;
        this.productCacheService = productCacheService;
    }

    public List<ProductSummaryResponse> findProducts(String keyword) {
        String normalizedKeyword = keyword == null ? null : keyword.trim();
        return productMapper.findOnSaleProducts(normalizedKeyword).stream()
                .map(product -> new ProductSummaryResponse(
                        product.getId(),
                        product.getName(),
                        product.getSubtitle()))
                .toList();
    }

    public ProductDetailResponse findProduct(long productId) {
        ProductCacheLookup cacheLookup = productCacheService.get(productId);
        if (cacheLookup.status() == ProductCacheLookup.Status.HIT) {
            return cacheLookup.product();
        }
        if (cacheLookup.status() == ProductCacheLookup.Status.NEGATIVE_HIT) {
            throw productNotFound(productId);
        }

        Product product = productMapper.findOnSaleProductById(productId).orElse(null);
        if (product == null) {
            productCacheService.putNotFound(productId);
            throw productNotFound(productId);
        }

        List<SkuResponse> skus = productMapper.findActiveSkusByProductId(productId).stream()
                .map(sku -> new SkuResponse(
                        sku.getId(),
                        sku.getSkuCode(),
                        sku.getName(),
                        sku.getPrice()))
                .toList();

        ProductDetailResponse response = new ProductDetailResponse(
                product.getId(),
                product.getName(),
                product.getSubtitle(),
                product.getDescription(),
                skus);
        productCacheService.put(response);
        return response;
    }

    private ResourceNotFoundException productNotFound(long productId) {
        return new ResourceNotFoundException(
                "PRODUCT_NOT_FOUND",
                "Product " + productId + " was not found");
    }
}
