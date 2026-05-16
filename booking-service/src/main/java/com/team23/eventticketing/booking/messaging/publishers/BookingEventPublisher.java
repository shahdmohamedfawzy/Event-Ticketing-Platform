package com.team23.eventticketing.booking.messaging.publishers;

import com.team23.eventticketing.booking.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.contracts.events.BookingPlacedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class BookingEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(BookingEventPublisher.class);
    private static final String CORRELATION_HEADER = "X-Correlation-ID";

    private final RabbitTemplate rabbitTemplate;

    public BookingEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishBookingPlaced(BookingPlacedEvent payload) {
        publish(RabbitMQConfig.BOOKING_PLACED_KEY, payload, payload.bookingId());
    }

    public void publishBookingCompleted(BookingCompletedEvent payload) {
        publish(RabbitMQConfig.BOOKING_COMPLETED_KEY, payload, payload.bookingId());
    }

    public void publishBookingCancelled(BookingCancelledEvent payload) {
        publish(RabbitMQConfig.BOOKING_CANCELLED_KEY, payload, payload.bookingId());
    }

    private void publish(String routingKey, Object payload, Long bookingId) {
        // Spec §8 race window: if we're inside an @Transactional method, the AMQP
        // send must wait until the JPA commit lands. Otherwise a downstream consumer
        // can see a status change that gets rolled back, or race the writer's commit
        // (e.g. S5 consumes booking.completed → calls back via payment.initiated →
        //  S3's consumer reads CHECKED_IN because COMPLETING save hasn't flushed).
        // Defer via afterCommit when a synchronization is active; publish inline otherwise.
        final String correlationId = MDC.get("correlationId");
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    doPublish(routingKey, payload, bookingId, correlationId);
                }
            });
        } else {
            doPublish(routingKey, payload, bookingId, correlationId);
        }
    }

    private void doPublish(String routingKey, Object payload, Long bookingId, String correlationId) {
        MessagePostProcessor processor = forwardCorrelation(correlationId, routingKey);
        String prev = MDC.get("routingKey");
        try {
            MDC.put("routingKey", routingKey);
            rabbitTemplate.convertAndSend(RabbitMQConfig.BOOKING_EXCHANGE, routingKey, payload, processor);
            log.info("Published {} for booking={}", routingKey, bookingId);
        } finally {
            if (prev == null) {
                MDC.remove("routingKey");
            } else {
                MDC.put("routingKey", prev);
            }
        }
    }

    private MessagePostProcessor forwardCorrelation(String correlationId, String routingKey) {
        return (Message message) -> {
            if (correlationId != null) {
                message.getMessageProperties().setHeader(CORRELATION_HEADER, correlationId);
            }
            message.getMessageProperties().setHeader("routingKey", routingKey);
            return message;
        };
    }
}
