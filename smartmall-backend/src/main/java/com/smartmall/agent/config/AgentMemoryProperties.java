package com.smartmall.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartmall.agent.memory")
public class AgentMemoryProperties {

    private boolean enabled = true;
    private String keyPrefix = "smartmall:agent:conversation:";
    private String lockKeyPrefix = "smartmall:lock:agent:conversation:";
    private Duration ttl = Duration.ofMinutes(30);
    private Duration lockWaitTime = Duration.ofSeconds(2);
    private int maxMessages = 8;
    private int maxMessageCharacters = 3000;
    private int maxContextCharacters = 12000;

    public String key(long userId, String conversationId) {
        return keyPrefix + userId + ":" + conversationId;
    }

    public String lockKey(long userId, String conversationId) {
        return lockKeyPrefix + userId + ":" + conversationId;
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getKeyPrefix() { return keyPrefix; }
    public void setKeyPrefix(String keyPrefix) { this.keyPrefix = keyPrefix; }
    public String getLockKeyPrefix() { return lockKeyPrefix; }
    public void setLockKeyPrefix(String lockKeyPrefix) { this.lockKeyPrefix = lockKeyPrefix; }
    public Duration getTtl() { return ttl; }
    public void setTtl(Duration ttl) { this.ttl = ttl; }
    public Duration getLockWaitTime() { return lockWaitTime; }
    public void setLockWaitTime(Duration lockWaitTime) { this.lockWaitTime = lockWaitTime; }
    public int getMaxMessages() { return maxMessages; }
    public void setMaxMessages(int maxMessages) { this.maxMessages = maxMessages; }
    public int getMaxMessageCharacters() { return maxMessageCharacters; }
    public void setMaxMessageCharacters(int maxMessageCharacters) { this.maxMessageCharacters = maxMessageCharacters; }
    public int getMaxContextCharacters() { return maxContextCharacters; }
    public void setMaxContextCharacters(int maxContextCharacters) { this.maxContextCharacters = maxContextCharacters; }
}
