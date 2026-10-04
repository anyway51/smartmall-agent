package com.smartmall.product;

import com.smartmall.product.cache.ProductCacheProperties;
import com.smartmall.product.cache.ProductCacheRebuildLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductCacheRebuildLockTest {

    @Mock private ObjectProvider<RedissonClient> redissonClients;
    @Mock private RedissonClient redissonClient;
    @Mock private RLock lock;

    private ProductCacheRebuildLock rebuildLock;

    @BeforeEach
    void setUp() {
        ProductCacheProperties properties = new ProductCacheProperties();
        properties.setRebuildLockWaitTime(Duration.ofSeconds(2));
        rebuildLock = new ProductCacheRebuildLock(redissonClients, properties);
    }

    @Test
    void shouldExecuteCriticalSectionAndReleaseOwnedLock() throws Exception {
        when(redissonClients.getIfAvailable()).thenReturn(redissonClient);
        when(redissonClient.getLock("smartmall:lock:product:detail:1")).thenReturn(lock);
        when(lock.tryLock(2_000, TimeUnit.MILLISECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        String result = rebuildLock.execute(1L, () -> "rebuilt", () -> "fallback");

        assertThat(result).isEqualTo("rebuilt");
        verify(lock).unlock();
    }

    @Test
    void shouldUseFallbackWhenLockCannotBeAcquired() throws Exception {
        when(redissonClients.getIfAvailable()).thenReturn(redissonClient);
        when(redissonClient.getLock("smartmall:lock:product:detail:1")).thenReturn(lock);
        when(lock.tryLock(2_000, TimeUnit.MILLISECONDS)).thenReturn(false);

        String result = rebuildLock.execute(1L, () -> "rebuilt", () -> "fallback");

        assertThat(result).isEqualTo("fallback");
        verify(lock, never()).unlock();
    }

    @Test
    void shouldUseFallbackWhenRedissonIsUnavailable() {
        when(redissonClients.getIfAvailable()).thenReturn(null);

        String result = rebuildLock.execute(1L, () -> "rebuilt", () -> "fallback");

        assertThat(result).isEqualTo("fallback");
    }
}
