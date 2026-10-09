package com.smartmall.payment.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartmall.messaging.payment")
public class PaymentMessagingProperties {

    private String exchange = "smartmall.payment.exchange";
    private String routingKey = "payment.success";
    private String queue = "smartmall.order.payment-success.queue";
    private String deadLetterExchange = "smartmall.payment.dlx";
    private String deadLetterRoutingKey = "payment.success.dead";
    private String deadLetterQueue = "smartmall.order.payment-success.dlq";
    private int maxAttempts = 3;
    private Duration confirmTimeout = Duration.ofSeconds(3);
    private boolean listenerAutoStartup = true;

    public String getExchange() {
        return exchange;
    }

    public void setExchange(String exchange) {
        this.exchange = exchange;
    }

    public String getRoutingKey() {
        return routingKey;
    }

    public void setRoutingKey(String routingKey) {
        this.routingKey = routingKey;
    }

    public String getQueue() {
        return queue;
    }

    public void setQueue(String queue) {
        this.queue = queue;
    }

    public String getDeadLetterExchange() {
        return deadLetterExchange;
    }

    public void setDeadLetterExchange(String deadLetterExchange) {
        this.deadLetterExchange = deadLetterExchange;
    }

    public String getDeadLetterRoutingKey() {
        return deadLetterRoutingKey;
    }

    public void setDeadLetterRoutingKey(String deadLetterRoutingKey) {
        this.deadLetterRoutingKey = deadLetterRoutingKey;
    }

    public String getDeadLetterQueue() {
        return deadLetterQueue;
    }

    public void setDeadLetterQueue(String deadLetterQueue) {
        this.deadLetterQueue = deadLetterQueue;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public Duration getConfirmTimeout() {
        return confirmTimeout;
    }

    public void setConfirmTimeout(Duration confirmTimeout) {
        this.confirmTimeout = confirmTimeout;
    }

    public boolean isListenerAutoStartup() {
        return listenerAutoStartup;
    }

    public void setListenerAutoStartup(boolean listenerAutoStartup) {
        this.listenerAutoStartup = listenerAutoStartup;
    }
}
