package com.team23.eventticketing.booking.saga;

import com.team23.eventticketing.booking.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.booking.messaging.publishers.BookingEventPublisher;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.observer.MongoEventLogger;
import com.team23.eventticketing.booking.repository.BookingRepository;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.EventRatedEvent;
import com.team23.eventticketing.contracts.events.EventStatusChangedEvent;
import com.team23.eventticketing.contracts.events.PaymentCompletedEvent;
import com.team23.eventticketing.contracts.events.PaymentFailedEvent;
import com.team23.eventticketing.contracts.events.PaymentInitiatedEvent;
import com.team23.eventticketing.contracts.events.PaymentRefundedEvent;
import com.team23.eventticketing.contracts.events.TicketCancelledEvent;
import com.team23.eventticketing.contracts.events.TicketIssuedEvent;
import com.team23.eventticketing.contracts.events.TicketStatusChangedEvent;
import com.team23.eventticketing.contracts.events.UserDeactivatedEvent;
import com.team23.eventticketing.contracts.events.UserRegisteredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RabbitListener(queues = RabbitMQConfig.SAGA_FEEDBACK_QUEUE)
public class PaymentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventConsumer.class);
    private static final String CORRELATION_HEADER = "X-Correlation-ID";

    private final BookingRepository bookingRepository;
    private final BookingEventPublisher publisher;
    private final TicketEventConsumer ticketEventConsumer;
    private final MongoEventLogger mongoEventLogger;

    public PaymentEventConsumer(BookingRepository bookingRepository,
                                BookingEventPublisher publisher,
                                TicketEventConsumer ticketEventConsumer,
                                MongoEventLogger mongoEventLogger) {
        this.bookingRepository = bookingRepository;
        this.publisher = publisher;
        this.ticketEventConsumer = ticketEventConsumer;
        this.mongoEventLogger = mongoEventLogger;
    }

    @RabbitHandler
    @Transactional
    public void onPaymentInitiated(PaymentInitiatedEvent event,
                                   @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                   @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(), () -> {
            log.info("Consuming {} for booking={}", routingKey, event.bookingId());
            transitionGuarded(event.bookingId(), BookingStatus.COMPLETING, BookingStatus.PAYMENT_PENDING, routingKey);
        });
    }

    @RabbitHandler
    @Transactional
    public void onPaymentCompleted(PaymentCompletedEvent event,
                                   @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                   @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(), () -> {
            log.info("Consuming {} for booking={}", routingKey, event.bookingId());
            transitionGuarded(event.bookingId(), BookingStatus.PAYMENT_PENDING, BookingStatus.PAID, routingKey);
        });
    }

    /**
     * Compensation trigger: on payment failure mark the booking PAYMENT_FAILED
     * and publish booking.cancelled so S1/S2/S4/S5 reverse their local state.
     */
    @RabbitHandler
    @Transactional
    public void onPaymentFailed(PaymentFailedEvent event,
                                @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(), () -> {
            log.info("Consuming {} for booking={}", routingKey, event.bookingId());
            Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
            if (booking == null) {
                log.warn("payment.failed for unknown bookingId={}, ignoring", event.bookingId());
                return;
            }
            if (booking.getStatus() != BookingStatus.PAYMENT_PENDING) {
                log.info("Skipping payment.failed for booking={}: status={} (expected PAYMENT_PENDING)",
                        booking.getId(), booking.getStatus());
                return;
            }
            BookingStatus previous = booking.getStatus();
            booking.setStatus(BookingStatus.PAYMENT_FAILED);
            Booking saved = bookingRepository.save(booking);
            log.info("Booking {} transitioning {} → {}", saved.getId(), previous, BookingStatus.PAYMENT_FAILED);
            log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());

            publisher.publishBookingCancelled(new BookingCancelledEvent(
                    booking.getId(), booking.getUserId(), booking.getEventId(),
                    event.reason() == null ? "payment_failed" : event.reason()));
            log.info("Processed {} for booking={}", routingKey, booking.getId());
        });
    }

    @RabbitHandler
    @Transactional
    public void onPaymentRefunded(PaymentRefundedEvent event,
                                  @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                  @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(), () -> {
            log.info("Consuming {} for booking={}", routingKey, event.bookingId());
            Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
            if (booking == null) {
                log.warn("payment.refunded for unknown bookingId={}, ignoring", event.bookingId());
                return;
            }
            if (booking.getStatus() == BookingStatus.REFUNDED) {
                log.info("Skipping payment.refunded for booking={}: already REFUNDED", booking.getId());
                return;
            }
            if (booking.getStatus() != BookingStatus.PAYMENT_FAILED
                    && booking.getStatus() != BookingStatus.CANCELLED
                    && booking.getStatus() != BookingStatus.PAID) {
                log.info("Skipping payment.refunded for booking={}: status={} (expected PAYMENT_FAILED, CANCELLED or PAID)",
                        booking.getId(), booking.getStatus());
                return;
            }
            BookingStatus previous = booking.getStatus();
            booking.setStatus(BookingStatus.REFUNDED);
            Booking saved = bookingRepository.save(booking);
            log.info("Booking {} transitioning {} → {}", saved.getId(), previous, BookingStatus.REFUNDED);
            log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());
            log.info("Processed {} for booking={}", routingKey, booking.getId());
        });
    }

    @RabbitHandler
    public void onTicketIssued(TicketIssuedEvent event,
                               @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                               @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(),
                () -> ticketEventConsumer.handleTicketIssued(event, routingKey));
    }

    // ---------------------------------------------------------------------
    // M3 §2.10 — audit-only consumers. booking-service is listed as a
    // consumer for these routing keys but does not mutate booking state in
    // response. Each handler writes a MongoDB audit record (best-effort,
    // soft-dep) and returns. The corresponding bindings are declared in
    // RabbitMQConfig so the queue receives the deliveries.
    // ---------------------------------------------------------------------

    @RabbitHandler
    public void onTicketStatusChanged(TicketStatusChangedEvent event,
                                      @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                      @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(), () -> {
            log.info("Consuming {} for booking={}, ticket={}, newStatus={}",
                    routingKey, event.bookingId(), event.ticketId(), event.newStatus());
            audit("TICKET_STATUS_CHANGED_AUDIT", java.util.Map.of(
                    "bookingId", event.bookingId(),
                    "ticketId", event.ticketId(),
                    "newStatus", event.newStatus()));
        });
    }

    @RabbitHandler
    public void onTicketCancelled(TicketCancelledEvent event,
                                  @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                  @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(), () -> {
            log.info("Consuming {} for booking={}, ticket={}", routingKey, event.bookingId(), event.ticketId());
            audit("TICKET_CANCELLED_AUDIT", java.util.Map.of(
                    "bookingId", event.bookingId(),
                    "ticketId", event.ticketId()));
        });
    }

    @RabbitHandler
    public void onUserRegistered(UserRegisteredEvent event,
                                 @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                 @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, null, () -> {
            log.info("Consuming {} for userId={}", routingKey, event.userId());
            audit("USER_REGISTERED_AUDIT", java.util.Map.of(
                    "userId", event.userId(),
                    "email", event.email() == null ? "" : event.email(),
                    "role", event.role() == null ? "" : event.role()));
        });
    }

    @RabbitHandler
    public void onUserDeactivated(UserDeactivatedEvent event,
                                  @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                  @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, null, () -> {
            log.info("Consuming {} for userId={}", routingKey, event.userId());
            audit("USER_DEACTIVATED_AUDIT", java.util.Map.of("userId", event.userId()));
        });
    }

    @RabbitHandler
    public void onEventStatusChanged(EventStatusChangedEvent event,
                                     @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                                     @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, null, () -> {
            log.info("Consuming {} for eventId={}, {} → {}",
                    routingKey, event.eventId(), event.oldStatus(), event.newStatus());
            audit("EVENT_STATUS_CHANGED_AUDIT", java.util.Map.of(
                    "eventId", event.eventId(),
                    "oldStatus", event.oldStatus() == null ? "" : event.oldStatus(),
                    "newStatus", event.newStatus() == null ? "" : event.newStatus()));
        });
    }

    @RabbitHandler
    public void onEventRated(EventRatedEvent event,
                             @Header(name = CORRELATION_HEADER, required = false) String correlationId,
                             @Header(name = AmqpHeaders.RECEIVED_ROUTING_KEY, required = false) String routingKey) {
        withContext(correlationId, routingKey, event.bookingId(), () -> {
            log.info("Consuming {} for eventId={}, bookingId={}, rating={}",
                    routingKey, event.eventId(), event.bookingId(), event.rating());
            audit("EVENT_RATED_AUDIT", java.util.Map.of(
                    "eventId", event.eventId(),
                    "bookingId", event.bookingId() == null ? -1L : event.bookingId(),
                    "rating", event.rating() == null ? 0.0 : event.rating(),
                    "userId", event.userId() == null ? -1L : event.userId()));
        });
    }

    private void audit(String action, java.util.Map<String, Object> payload) {
        try {
            mongoEventLogger.onEvent(action, payload);
        } catch (RuntimeException e) {
            log.warn("Mongo audit for {} failed (soft): {}", action, e.getMessage());
        }
    }

    private void transitionGuarded(Long bookingId, BookingStatus expectedSource,
                                   BookingStatus target, String routingKey) {
        Booking booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null) {
            log.warn("{} for unknown bookingId={}, ignoring", routingKey, bookingId);
            return;
        }
        if (booking.getStatus() != expectedSource) {
            log.info("Skipping {} for booking={}: status={} (expected {})",
                    routingKey, bookingId, booking.getStatus(), expectedSource);
            return;
        }
        BookingStatus previous = booking.getStatus();
        booking.setStatus(target);
        Booking saved = bookingRepository.save(booking);
        log.info("Booking {} transitioning {} → {}", bookingId, previous, target);
        log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());
        log.info("Processed {} for booking={}", routingKey, bookingId);
    }

    private void withContext(String correlationId, String routingKey, Long bookingId, Runnable body) {
        if (correlationId != null) MDC.put("correlationId", correlationId);
        if (routingKey != null) MDC.put("routingKey", routingKey);
        if (bookingId != null) MDC.put("bookingId", String.valueOf(bookingId));
        try {
            body.run();
        } catch (RuntimeException e) {
            log.error("Failed to process {}: {}", routingKey, e.getMessage(), e);
            throw e;
        } finally {
            MDC.remove("correlationId");
            MDC.remove("routingKey");
            MDC.remove("bookingId");
        }
    }
}
