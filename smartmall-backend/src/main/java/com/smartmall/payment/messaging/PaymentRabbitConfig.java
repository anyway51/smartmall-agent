package com.smartmall.payment.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentRabbitConfig {

    @Bean
    public DirectExchange paymentExchange(PaymentMessagingProperties properties) {
        return new DirectExchange(properties.getExchange(), true, false);
    }

    @Bean
    public Queue paymentSuccessQueue(PaymentMessagingProperties properties) {
        return new Queue(properties.getQueue(), true);
    }

    @Bean
    public Binding paymentSuccessBinding(
            Queue paymentSuccessQueue,
            DirectExchange paymentExchange,
            PaymentMessagingProperties properties) {
        return BindingBuilder.bind(paymentSuccessQueue)
                .to(paymentExchange)
                .with(properties.getRoutingKey());
    }

    @Bean
    public MessageConverter rabbitJsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
