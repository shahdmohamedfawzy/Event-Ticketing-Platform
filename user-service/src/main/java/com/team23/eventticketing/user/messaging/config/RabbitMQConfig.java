package com.team23.eventticketing.user.messaging.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String USER_EXCHANGE          = "user.events";
    public static final String BOOKING_SAGA_QUEUE     = "user.booking.saga-listener";
    public static final String BOOKING_SAGA_DLQ       = "user.booking.saga-listener.dlq";
    public static final String BOOKING_SAGA_DLX       = "user.booking.saga-listener.dlx";
    public static final String USER_REGISTERED_KEY    = "user.registered";
    public static final String USER_DEACTIVATED_KEY   = "user.deactivated";
    public static final String BOOKING_COMPLETED_KEY  = "booking.completed";
    public static final String BOOKING_CANCELLED_KEY  = "booking.cancelled";

    @Bean
    public TopicExchange userEventsExchange() {
        return new TopicExchange(USER_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange bookingEventsExchangeRef() {
        return new TopicExchange("booking.events", true, false);
    }

    @Bean
    public DirectExchange bookingSagaDlx() {
        return new DirectExchange(BOOKING_SAGA_DLX, true, false);
    }

    @Bean
    public Queue bookingSagaDlq() {
        return QueueBuilder.durable(BOOKING_SAGA_DLQ).build();
    }

    @Bean
    public Binding bookingSagaDlqBinding() {
        return BindingBuilder.bind(bookingSagaDlq()).to(bookingSagaDlx()).with(BOOKING_SAGA_DLQ);
    }

    @Bean
    public Queue bookingSagaQueue() {
        return QueueBuilder.durable(BOOKING_SAGA_QUEUE)
                .withArgument("x-dead-letter-exchange", BOOKING_SAGA_DLX)
                .withArgument("x-dead-letter-routing-key", BOOKING_SAGA_DLQ)
                .build();
    }

    @Bean
    public Binding bookingCompletedBinding() {
        return BindingBuilder.bind(bookingSagaQueue()).to(bookingEventsExchangeRef()).with(BOOKING_COMPLETED_KEY);
    }

    @Bean
    public Binding bookingCancelledBinding() {
        return BindingBuilder.bind(bookingSagaQueue()).to(bookingEventsExchangeRef()).with(BOOKING_CANCELLED_KEY);
    }

    @Bean
    public JacksonJsonMessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter());
        return template;
    }
}

