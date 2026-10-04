package com.smartmall.product.cache;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
public class ProductCacheRebuildLock {

    private static final Logger log = LoggerFactory.getLogger(ProductCacheRebuildLock.class);

    private final ObjectProvider<RedissonClient> redissonClients;
    private final ProductCacheProperties properties;

    public ProductCacheRebuildLock(
            ObjectProvider<RedissonClient> redissonClients,
            ProductCacheProperties properties) {
        this.redissonClients = redissonClients;
        this.properties = properties;
    }

    public <T> T execute(long productId, Supplier<T> lockedAction, Supplier<T> fallbackAction) {
        if (!properties.isRebuildLockEnabled()) {
            return lockedAction.get();
        }

        RedissonClient client = redissonClients.getIfAvailable();
        if (client == null) {
            return fallbackAction.get();
        }

        RLock lock;
        boolean acquired;
        try {
            lock = client.getLock(properties.rebuildLockKey(productId));
            acquired = lock.tryLock(
                    properties.getRebuildLockWaitTime().toMillis(),
                    TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while waiting for product {} cache rebuild lock", productId);
            return fallbackAction.get();
        } catch (RuntimeException exception) {
            log.warn("Product {} cache rebuild lock is unavailable; falling back to MySQL: {}",
                    productId, exception.getMessage());
            log.debug("Product cache rebuild lock failure details", exception);
            return fallbackAction.get();
        }

        if (!acquired) {
            return fallbackAction.get();
        }

        try {
            return lockedAction.get();
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RuntimeException exception) {
                log.warn("Could not release product {} cache rebuild lock: {}",
                        productId, exception.getMessage());
                log.debug("Product cache rebuild unlock failure details", exception);
            }
        }
    }
}
