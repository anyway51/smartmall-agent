package com.smartmall.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.product.cache.ProductCacheLookup;
import com.smartmall.product.cache.ProductCacheProperties;
import com.smartmall.product.cache.ProductCacheService;
import com.smartmall.product.dto.ProductDetailResponse;
import com.smartmall.product.dto.SkuResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductCacheServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private ObjectMapper objectMapper;
    private ProductCacheProperties properties;
    private ProductCacheService cacheService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        properties = new ProductCacheProperties();
        properties.setTtl(Duration.ofMinutes(5));
        properties.setTtlJitter(Duration.ofMinutes(1));
        properties.setNullTtl(Duration.ofSeconds(30));
        cacheService = new ProductCacheService(redisTemplate, objectMapper, properties);
    }

    @Test
    void shouldReturnCachedProduct() throws Exception {
        ProductDetailResponse product = productDetail();
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("smartmall:product:detail:1"))
                .thenReturn(objectMapper.writeValueAsString(product));

        ProductCacheLookup lookup = cacheService.get(1L);

        assertThat(lookup.status()).isEqualTo(ProductCacheLookup.Status.HIT);
        assertThat(lookup.product()).isEqualTo(product);
    }

    @Test
    void shouldReturnNegativeHitForNullMarker() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("smartmall:product:detail:999"))
                .thenReturn("__SMARTMALL_NULL__");

        ProductCacheLookup lookup = cacheService.get(999L);

        assertThat(lookup.status()).isEqualTo(ProductCacheLookup.Status.NEGATIVE_HIT);
        assertThat(lookup.product()).isNull();
    }

    @Test
    void shouldFallBackToCacheMissWhenRedisReadFails() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString()))
                .thenThrow(new DataAccessResourceFailureException("Redis unavailable"));

        ProductCacheLookup lookup = cacheService.get(1L);

        assertThat(lookup.status()).isEqualTo(ProductCacheLookup.Status.MISS);
    }

    @Test
    void shouldStoreProductWithRandomizedTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        ProductDetailResponse product = productDetail();

        cacheService.put(product);

        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(valueOperations).set(
                org.mockito.ArgumentMatchers.eq("smartmall:product:detail:1"),
                anyString(),
                ttl.capture());
        assertThat(ttl.getValue()).isBetween(
                Duration.ofMinutes(5),
                Duration.ofMinutes(6));
    }

    @Test
    void shouldStoreMissingProductForShortTime() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        cacheService.putNotFound(999L);

        verify(valueOperations).set(
                "smartmall:product:detail:999",
                "__SMARTMALL_NULL__",
                Duration.ofSeconds(30));
    }

    @Test
    void shouldReturnMySqlResultEvenWhenRedisWriteFails() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        doThrow(new DataAccessResourceFailureException("Redis unavailable"))
                .when(valueOperations)
                .set(anyString(), anyString(), any(Duration.class));

        assertThatCode(() -> cacheService.put(productDetail()))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldSkipRedisWhenCacheIsDisabled() {
        properties.setEnabled(false);

        ProductCacheLookup lookup = cacheService.get(1L);
        cacheService.put(productDetail());
        cacheService.putNotFound(999L);

        assertThat(lookup.status()).isEqualTo(ProductCacheLookup.Status.MISS);
        verify(redisTemplate, never()).opsForValue();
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
