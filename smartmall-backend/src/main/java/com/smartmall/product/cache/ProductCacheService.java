package com.smartmall.product.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmall.product.dto.ProductDetailResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class ProductCacheService {

    static final String NULL_MARKER = "__SMARTMALL_NULL__";

    private static final Logger log = LoggerFactory.getLogger(ProductCacheService.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final ProductCacheProperties properties;

    public ProductCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            ProductCacheProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public ProductCacheLookup get(long productId) {
        if (!properties.isEnabled()) {
            return ProductCacheLookup.miss();
        }

        String key = properties.key(productId);
        try {
            String cachedValue = redisTemplate.opsForValue().get(key);
            if (cachedValue == null) {
                return ProductCacheLookup.miss();
            }
            if (NULL_MARKER.equals(cachedValue)) {
                return ProductCacheLookup.negativeHit();
            }
            return ProductCacheLookup.hit(
                    objectMapper.readValue(cachedValue, ProductDetailResponse.class));
        } catch (JsonProcessingException exception) {
            log.warn("Ignoring invalid product cache value for key {}", key, exception);
            evict(productId);
            return ProductCacheLookup.miss();
        } catch (DataAccessException exception) {
            log.warn(
                    "Redis read failed for product {}; falling back to MySQL: {}",
                    productId,
                    exception.getMessage());
            log.debug("Redis read failure details for product {}", productId, exception);
            return ProductCacheLookup.miss();
        }
    }

    public void put(ProductDetailResponse product) {
        if (!properties.isEnabled()) {
            return;
        }

        try {
            String value = objectMapper.writeValueAsString(product);
            redisTemplate.opsForValue().set(
                    properties.key(product.id()),
                    value,
                    randomizedTtl());
        } catch (JsonProcessingException exception) {
            log.warn("Could not serialize product {} for Redis cache", product.id(), exception);
        } catch (DataAccessException exception) {
            log.warn(
                    "Redis write failed for product {}; returning MySQL result: {}",
                    product.id(),
                    exception.getMessage());
            log.debug("Redis write failure details for product {}", product.id(), exception);
        }
    }

    public void putNotFound(long productId) {
        if (!properties.isEnabled()) {
            return;
        }

        try {
            redisTemplate.opsForValue().set(
                    properties.key(productId),
                    NULL_MARKER,
                    properties.getNullTtl());
        } catch (DataAccessException exception) {
            log.warn(
                    "Redis negative-cache write failed for product {}: {}",
                    productId,
                    exception.getMessage());
            log.debug("Redis negative-cache failure details for product {}", productId, exception);
        }
    }

    public void evict(long productId) {
        if (!properties.isEnabled()) {
            return;
        }

        try {
            redisTemplate.delete(properties.key(productId));
        } catch (DataAccessException exception) {
            log.warn(
                    "Redis cache eviction failed for product {}: {}",
                    productId,
                    exception.getMessage());
            log.debug("Redis cache eviction failure details for product {}", productId, exception);
        }
    }

    private Duration randomizedTtl() {
        long jitterMillis = Math.max(0, properties.getTtlJitter().toMillis());
        if (jitterMillis == 0) {
            return properties.getTtl();
        }
        long randomMillis = ThreadLocalRandom.current().nextLong(jitterMillis + 1);
        return properties.getTtl().plusMillis(randomMillis);
    }
}
