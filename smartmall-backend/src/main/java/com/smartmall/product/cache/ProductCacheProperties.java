package com.smartmall.product.cache;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartmall.cache.product")
public class ProductCacheProperties {

    private boolean enabled = true;
    private String keyPrefix = "smartmall:product:detail:";
    private Duration ttl = Duration.ofMinutes(5);
    private Duration ttlJitter = Duration.ofMinutes(1);
    private Duration nullTtl = Duration.ofSeconds(30);
    private boolean rebuildLockEnabled = true;
    private String rebuildLockKeyPrefix = "smartmall:lock:product:detail:";
    private Duration rebuildLockWaitTime = Duration.ofSeconds(2);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public Duration getTtl() {
        return ttl;
    }

    public void setTtl(Duration ttl) {
        this.ttl = ttl;
    }

    public Duration getTtlJitter() {
        return ttlJitter;
    }

    public void setTtlJitter(Duration ttlJitter) {
        this.ttlJitter = ttlJitter;
    }

    public Duration getNullTtl() {
        return nullTtl;
    }

    public void setNullTtl(Duration nullTtl) {
        this.nullTtl = nullTtl;
    }

    public boolean isRebuildLockEnabled() {
        return rebuildLockEnabled;
    }

    public void setRebuildLockEnabled(boolean rebuildLockEnabled) {
        this.rebuildLockEnabled = rebuildLockEnabled;
    }

    public String getRebuildLockKeyPrefix() {
        return rebuildLockKeyPrefix;
    }

    public void setRebuildLockKeyPrefix(String rebuildLockKeyPrefix) {
        this.rebuildLockKeyPrefix = rebuildLockKeyPrefix;
    }

    public Duration getRebuildLockWaitTime() {
        return rebuildLockWaitTime;
    }

    public void setRebuildLockWaitTime(Duration rebuildLockWaitTime) {
        this.rebuildLockWaitTime = rebuildLockWaitTime;
    }

    public String key(long productId) {
        return keyPrefix + productId;
    }

    public String rebuildLockKey(long productId) {
        return rebuildLockKeyPrefix + productId;
    }
}
