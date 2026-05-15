package com.team23.eventticketing.event.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;

@Configuration
public class EventEventConfig {

    @Bean
    public TopicExchange eventExchange() {
        return new TopicExchange("event.events", true, false);
    }

    @Bean
    public TopicExchange bookingExchange() {
        return new TopicExchange("booking.events", true, false);
    }

    @Bean
    public DirectExchange eventDlx() {
        return new DirectExchange("event.dlx", true, false);
    }


    @Bean
    public Queue eventBookingSagaListenerQueue() {
        return QueueBuilder.durable("event.booking.saga-listener")
                .withArgument("x-dead-letter-exchange", "event.dlx")
                .withArgument("x-dead-letter-routing-key", "event.booking.failed")
                .build();
    }

    @Bean
    public Queue eventBookingSagaListenerDlq() {
        return QueueBuilder.durable("event.booking.saga-listener.dlq").build();
    }


    @Bean
    public Binding dlqBinding() {
        return BindingBuilder.bind(eventBookingSagaListenerDlq())
                .to(eventDlx())
                .with("event.booking.failed");
    }

    @Bean
    public Binding bookingPlacedBinding() {
        return BindingBuilder.bind(eventBookingSagaListenerQueue())
                .to(bookingExchange())
                .with("booking.placed");
    }

    @Bean
    public Binding bookingCompletedBinding() {
        return BindingBuilder.bind(eventBookingSagaListenerQueue())
                .to(bookingExchange())
                .with("booking.completed");
    }

    @Bean
    public Binding bookingCancelledBinding() {
        return BindingBuilder.bind(eventBookingSagaListenerQueue())
                .to(bookingExchange())
                .with("booking.cancelled");
    }

    @Bean
    public JacksonJsonMessageConverter jsonConverter() {
        return new JacksonJsonMessageConverter();
    }
}