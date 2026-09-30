package com.smartmall.product;

import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.product.dto.ProductSummaryResponse;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.Product;
import com.smartmall.product.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductMapper productMapper;

    @InjectMocks
    private ProductService productService;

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
        when(productMapper.findOnSaleProductById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.findProduct(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Product 99 was not found");
        verify(productMapper, never()).findActiveSkusByProductId(99L);
    }
}
