package com.smartmall.payment.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;

@Configuration
public class PaymentRabbitConfig {

    @Bean
    public DirectExchange paymentExchange(PaymentMessagingProperties properties) {
        return new DirectExchange(properties.getExchange(), true, false);
    }

    @Bean
    public Queue paymentSuccessQueue(PaymentMessagingProperties properties) {
        return QueueBuilder.durable(properties.getQueue())
                .deadLetterExchange(properties.getDeadLetterExchange())
                .deadLetterRoutingKey(properties.getDeadLetterRoutingKey())
                .build();
    }

    @Bean
    public Binding paymentSuccessBinding(
            @Qualifier("paymentSuccessQueue") Queue paymentSuccessQueue,
            @Qualifier("paymentExchange") DirectExchange paymentExchange,
            PaymentMessagingProperties properties) {
        return BindingBuilder.bind(paymentSuccessQueue)
                .to(paymentExchange)
                .with(properties.getRoutingKey());
    }

    @Bean
    public DirectExchange paymentDeadLetterExchange(PaymentMessagingProperties properties) {
        return new DirectExchange(properties.getDeadLetterExchange(), true, false);
    }

    @Bean
    public Queue paymentDeadLetterQueue(PaymentMessagingProperties properties) {
        return QueueBuilder.durable(properties.getDeadLetterQueue()).build();
    }

    @Bean
    public Binding paymentDeadLetterBinding(
            @Qualifier("paymentDeadLetterQueue") Queue paymentDeadLetterQueue,
            @Qualifier("paymentDeadLetterExchange") DirectExchange paymentDeadLetterExchange,
            PaymentMessagingProperties properties) {
        return BindingBuilder.bind(paymentDeadLetterQueue)
                .to(paymentDeadLetterExchange)
                .with(properties.getDeadLetterRoutingKey());
    }

    @Bean
    public MessageConverter rabbitJsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
