package com.smartmall.product.service;

import com.smartmall.common.exception.ResourceNotFoundException;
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

    public ProductService(ProductMapper productMapper) {
        this.productMapper = productMapper;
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
        Product product = productMapper.findOnSaleProductById(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "PRODUCT_NOT_FOUND",
                        "Product " + productId + " was not found"));

        List<SkuResponse> skus = productMapper.findActiveSkusByProductId(productId).stream()
                .map(sku -> new SkuResponse(
                        sku.getId(),
                        sku.getSkuCode(),
                        sku.getName(),
                        sku.getPrice()))
                .toList();

        return new ProductDetailResponse(
                product.getId(),
                product.getName(),
                product.getSubtitle(),
                product.getDescription(),
                skus);
    }
}
