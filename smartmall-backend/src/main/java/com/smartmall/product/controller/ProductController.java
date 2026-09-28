package com.smartmall.product.controller;

import com.smartmall.common.api.ApiResponse;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products", description = "Product and SKU query APIs")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(summary = "List on-sale products")
    public ApiResponse<List<ProductSummaryResponse>> listProducts(
            @RequestParam(required = false) @Size(max = 100) String keyword) {
        return ApiResponse.success(productService.findProducts(keyword));
    }

    @GetMapping("/{productId}")
    @Operation(summary = "Get one product and its active SKUs")
    public ApiResponse<ProductDetailResponse> getProduct(
            @PathVariable @Min(1) long productId) {
        return ApiResponse.success(productService.findProduct(productId));
    }
}
