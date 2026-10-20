package com.smartmall.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartmall.agent.runtime")
public class AgentRuntimeProperties {

    private boolean requestGuardEnabled = true;
    private boolean rateLimitEnabled = true;
    private String rateLimitKeyPrefix = "smartmall:agent:rate-limit:";
    private int requestsPerWindow = 30;
    private Duration rateLimitWindow = Duration.ofMinutes(1);
    private int maxToolCalls = 12;
    private Duration modelTimeout = Duration.ofSeconds(60);
    private int modelExecutorThreads = 4;
    private int modelExecutorQueueCapacity = 20;

    public boolean isRequestGuardEnabled() {
        return requestGuardEnabled;
    }

    public void setRequestGuardEnabled(boolean requestGuardEnabled) {
        this.requestGuardEnabled = requestGuardEnabled;
    }

    public boolean isRateLimitEnabled() {
        return rateLimitEnabled;
    }

    public void setRateLimitEnabled(boolean rateLimitEnabled) {
        this.rateLimitEnabled = rateLimitEnabled;
    }

    public String getRateLimitKeyPrefix() {
        return rateLimitKeyPrefix;
    }

    public void setRateLimitKeyPrefix(String rateLimitKeyPrefix) {
        this.rateLimitKeyPrefix = rateLimitKeyPrefix;
    }

    public int getRequestsPerWindow() {
        return requestsPerWindow;
    }

    public void setRequestsPerWindow(int requestsPerWindow) {
        this.requestsPerWindow = requestsPerWindow;
    }

    public Duration getRateLimitWindow() {
        return rateLimitWindow;
    }

    public void setRateLimitWindow(Duration rateLimitWindow) {
        this.rateLimitWindow = rateLimitWindow;
    }

    public int getMaxToolCalls() {
        return maxToolCalls;
    }

    public void setMaxToolCalls(int maxToolCalls) {
        this.maxToolCalls = maxToolCalls;
    }

    public Duration getModelTimeout() {
        return modelTimeout;
    }

    public void setModelTimeout(Duration modelTimeout) {
        this.modelTimeout = modelTimeout;
    }

    public int getModelExecutorThreads() {
        return modelExecutorThreads;
    }

    public void setModelExecutorThreads(int modelExecutorThreads) {
        this.modelExecutorThreads = modelExecutorThreads;
    }

    public int getModelExecutorQueueCapacity() {
        return modelExecutorQueueCapacity;
    }

    public void setModelExecutorQueueCapacity(int modelExecutorQueueCapacity) {
        this.modelExecutorQueueCapacity = modelExecutorQueueCapacity;
    }
}
