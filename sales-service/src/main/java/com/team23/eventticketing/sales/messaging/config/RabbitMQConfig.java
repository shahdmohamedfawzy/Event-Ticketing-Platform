package com.team23.eventticketing.sales.messaging.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String PAYMENT_EXCHANGE        = "payment.events";
    public static final String PAYMENT_SAGA_QUEUE      = "payment.saga-listener";
    public static final String PAYMENT_SAGA_DLQ        = "payment.saga-listener.dlq";
    public static final String PAYMENT_SAGA_DLX        = "payment.saga-listener.dlx";
    public static final String PAYMENT_INITIATED_KEY   = "payment.initiated";
    public static final String PAYMENT_COMPLETED_KEY   = "payment.completed";
    public static final String PAYMENT_FAILED_KEY      = "payment.failed";
    public static final String PAYMENT_REFUNDED_KEY    = "payment.refunded";
    public static final String BOOKING_COMPLETED_KEY   = "booking.completed";
    public static final String BOOKING_CANCELLED_KEY   = "booking.cancelled";

    @Bean
    public TopicExchange paymentEventsExchange() {
        return new TopicExchange(PAYMENT_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange bookingEventsExchangeRef() {
        return new TopicExchange("booking.events", true, false);
    }

    @Bean
    public DirectExchange paymentSagaDlx() {
        return new DirectExchange(PAYMENT_SAGA_DLX, true, false);
    }

    @Bean
    public Queue paymentSagaDlq() {
        return QueueBuilder.durable(PAYMENT_SAGA_DLQ).build();
    }

    @Bean
    public Binding paymentSagaDlqBinding() {
        return BindingBuilder.bind(paymentSagaDlq()).to(paymentSagaDlx()).with(PAYMENT_SAGA_DLQ);
    }

    @Bean
    public Queue paymentSagaQueue() {
        return QueueBuilder.durable(PAYMENT_SAGA_QUEUE)
                .withArgument("x-dead-letter-exchange", PAYMENT_SAGA_DLX)
                .withArgument("x-dead-letter-routing-key", PAYMENT_SAGA_DLQ)
                .build();
    }

    @Bean
    public Binding bookingCompletedBinding() {
        return BindingBuilder.bind(paymentSagaQueue()).to(bookingEventsExchangeRef()).with(BOOKING_COMPLETED_KEY);
    }

    @Bean
    public Binding bookingCancelledBinding() {
        return BindingBuilder.bind(paymentSagaQueue()).to(bookingEventsExchangeRef()).with(BOOKING_CANCELLED_KEY);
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

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

}


