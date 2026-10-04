package com.smartmall.product;

import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.product.cache.ProductCacheLookup;
import com.smartmall.product.cache.ProductCacheRebuildLock;
import com.smartmall.product.cache.ProductCacheService;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.dto.SkuResponse;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.Product;
import com.smartmall.product.model.ProductSku;
import com.smartmall.product.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.function.Supplier;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductMapper productMapper;

    @Mock
    private ProductCacheService productCacheService;

    @Mock
    private ProductCacheRebuildLock productCacheRebuildLock;

    @InjectMocks
    private ProductService productService;

    @org.junit.jupiter.api.BeforeEach
    void executeLockedActions() {
        org.mockito.Mockito.lenient().when(productCacheRebuildLock.execute(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get());
    }

    @Test
    void shouldTrimKeywordAndMapProducts() {
        Product product = new Product();
        product.setId(1L);
        product.setName("Mechanical Keyboard");
        product.setSubtitle("Quiet red switches");
        when(productMapper.findOnSaleProducts("keyboard")).thenReturn(List.of(product));

        List<ProductSummaryResponse> result = productService.findProducts("  keyboard  ");

        assertThat(result).singleElement().satisfies(response -> {
            assertThat(response.id()).isEqualTo(1L);
            assertThat(response.name()).isEqualTo("Mechanical Keyboard");
            assertThat(response.subtitle()).isEqualTo("Quiet red switches");
        });
        verify(productMapper).findOnSaleProducts("keyboard");
    }

    @Test
    void shouldRejectMissingProductWithoutQueryingSkus() {
        when(productCacheService.get(99L)).thenReturn(ProductCacheLookup.miss());
        when(productMapper.findOnSaleProductById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.findProduct(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Product 99 was not found");
        verify(productMapper, never()).findActiveSkusByProductId(99L);
        verify(productCacheService).putNotFound(99L);
    }

    @Test
    void shouldReturnCachedProductWithoutQueryingMySql() {
        ProductDetailResponse cachedProduct = productDetail();
        when(productCacheService.get(1L)).thenReturn(ProductCacheLookup.hit(cachedProduct));

        ProductDetailResponse result = productService.findProduct(1L);

        assertThat(result).isSameAs(cachedProduct);
        verify(productMapper, never()).findOnSaleProductById(1L);
        verify(productMapper, never()).findActiveSkusByProductId(1L);
    }

    @Test
    void shouldReturnNotFoundFromNegativeCacheWithoutQueryingMySql() {
        when(productCacheService.get(999L)).thenReturn(ProductCacheLookup.negativeHit());

        assertThatThrownBy(() -> productService.findProduct(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Product 999 was not found");

        verify(productMapper, never()).findOnSaleProductById(999L);
        verify(productMapper, never()).findActiveSkusByProductId(999L);
    }

    @Test
    void shouldLoadProductFromMySqlAndPopulateCacheOnMiss() {
        Product product = new Product();
        product.setId(1L);
        product.setName("Mechanical Keyboard");
        product.setSubtitle("Quiet red switches");
        product.setDescription("A compact keyboard");

        ProductSku sku = new ProductSku();
        sku.setId(10L);
        sku.setSkuCode("KB-RED");
        sku.setName("Red switch");
        sku.setPrice(new BigDecimal("399.00"));

        when(productCacheService.get(1L))
                .thenReturn(ProductCacheLookup.miss())
                .thenReturn(ProductCacheLookup.miss());
        when(productMapper.findOnSaleProductById(1L)).thenReturn(Optional.of(product));
        when(productMapper.findActiveSkusByProductId(1L)).thenReturn(List.of(sku));

        ProductDetailResponse result = productService.findProduct(1L);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.skus()).singleElement().satisfies(response ->
                assertThat(response.skuCode()).isEqualTo("KB-RED"));
        verify(productCacheService).put(result);
    }

    @Test
    void shouldDoubleCheckCacheAfterAcquiringRebuildLock() {
        ProductDetailResponse rebuiltByAnotherRequest = productDetail();
        when(productCacheService.get(1L))
                .thenReturn(ProductCacheLookup.miss())
                .thenReturn(ProductCacheLookup.hit(rebuiltByAnotherRequest));

        ProductDetailResponse result = productService.findProduct(1L);

        assertThat(result).isSameAs(rebuiltByAnotherRequest);
        verify(productMapper, never()).findOnSaleProductById(1L);
    }

    private ProductDetailResponse productDetail() {
        return new ProductDetailResponse(
                1L,
                "Mechanical Keyboard",
                "Quiet red switches",
                "A compact keyboard",
                List.of(new SkuResponse(
                        10L,
                        "KB-RED",
                        "Red switch",
                        new BigDecimal("399.00"))));
    }
}
