package com.smartmall.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartmall.agent.order-draft")
public class AgentOrderDraftProperties {

    private boolean enabled = true;
    private String keyPrefix = "smartmall:agent:order-draft:";
    private Duration ttl = Duration.ofMinutes(10);
    private int maxQuantity = 99;

    public String key(long userId, String conversationId, String draftId) {
        return keyPrefix + userId + ":" + conversationId + ":" + draftId;
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getKeyPrefix() { return keyPrefix; }
    public void setKeyPrefix(String keyPrefix) { this.keyPrefix = keyPrefix; }
    public Duration getTtl() { return ttl; }
    public void setTtl(Duration ttl) { this.ttl = ttl; }
    public int getMaxQuantity() { return maxQuantity; }
    public void setMaxQuantity(int maxQuantity) { this.maxQuantity = maxQuantity; }
}
