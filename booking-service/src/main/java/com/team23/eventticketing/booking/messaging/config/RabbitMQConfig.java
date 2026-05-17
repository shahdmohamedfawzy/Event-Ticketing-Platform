package com.team23.eventticketing.booking.messaging.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJacksonJavaTypeMapper;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String BOOKING_EXCHANGE          = "booking.events";
    public static final String USER_EXCHANGE             = "user.events";
    public static final String EVENT_EXCHANGE            = "event.events";
    public static final String SAGA_FEEDBACK_QUEUE       = "booking.saga-feedback";
    public static final String SAGA_FEEDBACK_DLQ         = "booking.saga-feedback.dlq";
    public static final String SAGA_FEEDBACK_DLX         = "booking.saga-feedback.dlx";
    public static final String BOOKING_PLACED_KEY        = "booking.placed";
    public static final String BOOKING_COMPLETED_KEY     = "booking.completed";
    public static final String BOOKING_CANCELLED_KEY     = "booking.cancelled";
    public static final String TICKET_ISSUED_KEY         = "ticket.issued";
    public static final String TICKET_STATUS_CHANGED_KEY = "ticket.status-changed";
    public static final String TICKET_CANCELLED_KEY      = "ticket.cancelled";
    public static final String PAYMENT_INITIATED_KEY     = "payment.initiated";
    public static final String PAYMENT_COMPLETED_KEY     = "payment.completed";
    public static final String PAYMENT_FAILED_KEY        = "payment.failed";
    public static final String PAYMENT_REFUNDED_KEY      = "payment.refunded";
    public static final String USER_REGISTERED_KEY       = "user.registered";
    public static final String USER_DEACTIVATED_KEY      = "user.deactivated";
    public static final String EVENT_STATUS_CHANGED_KEY  = "event.status-changed";
    public static final String EVENT_RATED_KEY           = "event.rated";

    @Bean
    public TopicExchange bookingEventsExchange() {
        return new TopicExchange(BOOKING_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange ticketEventsExchangeRef() {
        return new TopicExchange("ticket.events", true, false);
    }

    @Bean
    public TopicExchange paymentEventsExchangeRef() {
        return new TopicExchange("payment.events", true, false);
    }

    @Bean
    public TopicExchange userEventsExchangeRef() {
        return new TopicExchange(USER_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange eventEventsExchangeRef() {
        return new TopicExchange(EVENT_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange sagaFeedbackDlx() {
        return new DirectExchange(SAGA_FEEDBACK_DLX, true, false);
    }

    @Bean
    public Queue sagaFeedbackDlq() {
        return QueueBuilder.durable(SAGA_FEEDBACK_DLQ).build();
    }

    @Bean
    public Binding sagaFeedbackDlqBinding() {
        return BindingBuilder.bind(sagaFeedbackDlq()).to(sagaFeedbackDlx()).with(SAGA_FEEDBACK_DLQ);
    }

    @Bean
    public Queue sagaFeedbackQueue() {
        return QueueBuilder.durable(SAGA_FEEDBACK_QUEUE)
                .withArgument("x-dead-letter-exchange", SAGA_FEEDBACK_DLX)
                .withArgument("x-dead-letter-routing-key", SAGA_FEEDBACK_DLQ)
                .build();
    }

    @Bean
    public Binding ticketIssuedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(ticketEventsExchangeRef()).with(TICKET_ISSUED_KEY);
    }

    @Bean
    public Binding paymentInitiatedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(paymentEventsExchangeRef()).with(PAYMENT_INITIATED_KEY);
    }

    @Bean
    public Binding paymentCompletedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(paymentEventsExchangeRef()).with(PAYMENT_COMPLETED_KEY);
    }

    @Bean
    public Binding paymentFailedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(paymentEventsExchangeRef()).with(PAYMENT_FAILED_KEY);
    }

    @Bean
    public Binding paymentRefundedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(paymentEventsExchangeRef()).with(PAYMENT_REFUNDED_KEY);
    }

    // M3 §2.10: booking-service is listed as consumer for these routing keys.
    // Bookings are not state-mutated in response — handlers in PaymentEventConsumer
    // emit a MongoDB audit record only (booking_events collection).
    @Bean
    public Binding ticketStatusChangedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(ticketEventsExchangeRef()).with(TICKET_STATUS_CHANGED_KEY);
    }

    @Bean
    public Binding ticketCancelledBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(ticketEventsExchangeRef()).with(TICKET_CANCELLED_KEY);
    }

    @Bean
    public Binding userRegisteredBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(userEventsExchangeRef()).with(USER_REGISTERED_KEY);
    }

    @Bean
    public Binding userDeactivatedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(userEventsExchangeRef()).with(USER_DEACTIVATED_KEY);
    }

    @Bean
    public Binding eventStatusChangedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(eventEventsExchangeRef()).with(EVENT_STATUS_CHANGED_KEY);
    }

    @Bean
    public Binding eventRatedBinding() {
        return BindingBuilder.bind(sagaFeedbackQueue()).to(eventEventsExchangeRef()).with(EVENT_RATED_KEY);
    }

    @Bean
    public JacksonJsonMessageConverter messageConverter() {
        // Spring AMQP 3.x rejects unknown classes by default; the inbound
        // payment.* / ticket.issued payloads carry the contracts FQN in __TypeId__
        // and need to be in the trusted-packages set, otherwise the listener throws
        // and every delivery DLQs after retry.
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
        DefaultJacksonJavaTypeMapper typeMapper = new DefaultJacksonJavaTypeMapper();
        typeMapper.setTrustedPackages(
                "com.team23.eventticketing.contracts.events",
                "java.util",
                "java.lang");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter());
        return template;
    }
}

