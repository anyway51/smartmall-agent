package com.smartmall.payment.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smartmall.messaging.payment")
public class PaymentMessagingProperties {

    private String exchange = "smartmall.payment.exchange";
    private String routingKey = "payment.success";
    private String queue = "smartmall.order.payment-success.queue";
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

    public boolean isListenerAutoStartup() {
        return listenerAutoStartup;
    }

    public void setListenerAutoStartup(boolean listenerAutoStartup) {
        this.listenerAutoStartup = listenerAutoStartup;
    }
}
