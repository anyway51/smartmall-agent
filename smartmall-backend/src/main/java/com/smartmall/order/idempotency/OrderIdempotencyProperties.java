package com.smartmall.order.idempotency;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartmall.order.idempotency")
public class OrderIdempotencyProperties {

    private boolean enabled = true;
    private String keyPrefix = "smartmall:order:idempotency:";
    private Duration processingTtl = Duration.ofSeconds(30);
    private Duration completedTtl = Duration.ofHours(24);
    private Duration waitTimeout = Duration.ofSeconds(3);
    private Duration pollInterval = Duration.ofMillis(50);

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getKeyPrefix() { return keyPrefix; }
    public void setKeyPrefix(String keyPrefix) { this.keyPrefix = keyPrefix; }
    public Duration getProcessingTtl() { return processingTtl; }
    public void setProcessingTtl(Duration processingTtl) { this.processingTtl = processingTtl; }
    public Duration getCompletedTtl() { return completedTtl; }
    public void setCompletedTtl(Duration completedTtl) { this.completedTtl = completedTtl; }
    public Duration getWaitTimeout() { return waitTimeout; }
    public void setWaitTimeout(Duration waitTimeout) { this.waitTimeout = waitTimeout; }
    public Duration getPollInterval() { return pollInterval; }
    public void setPollInterval(Duration pollInterval) { this.pollInterval = pollInterval; }

    public String key(long userId, String idempotencyKey) {
        return keyPrefix + userId + ":" + idempotencyKey;
    }
}
