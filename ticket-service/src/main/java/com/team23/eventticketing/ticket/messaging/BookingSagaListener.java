package com.team23.eventticketing.ticket.messaging;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.contracts.events.BookingPlacedEvent;
import com.team23.eventticketing.ticket.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.ticket.model.Ticket;
import com.team23.eventticketing.ticket.model.TicketStatus;
import com.team23.eventticketing.ticket.observer.MongoEventLogger;
import com.team23.eventticketing.ticket.repository.TicketRepository;
import com.team23.eventticketing.ticket.service.TicketService;

/**
 * Consumes booking lifecycle events from RabbitMQ (queue {@code ticket.booking.saga-listener}).
 *
 * All handlers are naturally idempotent — re-delivery is safe:
 *  - booking.placed   : only backfills tickets whose eventId is NULL.
 *  - booking.completed: emits audit-only ticket.status-changed signals; never mutates ticket state.
 *  - booking.cancelled: only mutates tickets currently in VALID state; duplicates see none.
 */
@Component
public class BookingSagaListener {

    private static final Logger log = LoggerFactory.getLogger(BookingSagaListener.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final TicketRepository ticketRepository;
    private final TicketService ticketService;
    private final MongoEventLogger mongoEventLogger;

    public BookingSagaListener(TicketRepository ticketRepository,
                               TicketService ticketService,
                               MongoEventLogger mongoEventLogger) {
        this.ticketRepository = ticketRepository;
        this.ticketService = ticketService;
        this.mongoEventLogger = mongoEventLogger;
    }

    @RabbitListener(queues = RabbitMQConfig.BOOKING_SAGA_QUEUE)
    @Transactional
    public void onBookingEvent(Message message) {
        String routingKey = message.getMessageProperties() == null
                ? null
                : message.getMessageProperties().getReceivedRoutingKey();
        if (routingKey == null) {
            throw new IllegalArgumentException("Saga message missing routing key (poison) — routing to DLQ");
        }
        Map<String, Object> body = parseBody(message);
        switch (routingKey) {
            case RabbitMQConfig.BOOKING_PLACED_KEY    -> handleBookingPlaced(body);
            case RabbitMQConfig.BOOKING_COMPLETED_KEY -> handleBookingCompleted(body);
            case RabbitMQConfig.BOOKING_CANCELLED_KEY -> handleBookingCancelled(body);
            default -> throw new IllegalArgumentException(
                    "Saga listener: unknown routing key " + routingKey + " (poison) — routing to DLQ");
        }
    }

    private Map<String, Object> parseBody(Message message) {
        byte[] bytes = message.getBody();
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Saga message has empty body (poison) — routing to DLQ");
        }
        try {
            return MAPPER.readValue(new String(bytes, StandardCharsets.UTF_8), MAP_TYPE);
        } catch (IOException e) {
            throw new IllegalArgumentException(
                    "Saga message body is not valid JSON (" + bytes.length + " bytes, poison) — routing to DLQ: "
                            + e.getMessage(), e);
        }
    }

    private void handleBookingPlaced(Object payload) {
        BookingPlacedEvent event = asBookingPlaced(payload);
        if (event == null || event.bookingId() == null) return;

        int backfilled = 0;
        if (event.eventId() != null) {
            backfilled = ticketRepository.backfillEventIdForBooking(event.bookingId(), event.eventId());
        }
        log.info("booking.placed bookingId={} eventId={} backfilledTickets={}",
                event.bookingId(), event.eventId(), backfilled);
        mongoEventLogger.onEvent("SAGA_BOOKING_PLACED",
                Map.of("bookingId", event.bookingId(),
                       "eventId", event.eventId() == null ? "" : event.eventId(),
                       "backfilled", backfilled));
    }

    private void handleBookingCompleted(Object payload) {
        BookingCompletedEvent event = asBookingCompleted(payload);
        if (event == null || event.bookingId() == null) return;

        // Audit-only: publish ticket.status-changed per ticket; do NOT mutate ticket status.
        List<Ticket> tickets = ticketRepository.findByBookingId(event.bookingId());
        tickets.forEach(t -> ticketService.publishTicketStatusChanged(t, "BOOKING_COMPLETED"));
        log.info("booking.completed bookingId={} auditedTickets={}", event.bookingId(), tickets.size());
        mongoEventLogger.onEvent("SAGA_BOOKING_COMPLETED",
                Map.of("bookingId", event.bookingId(), "ticketCount", tickets.size()));
    }

    private void handleBookingCancelled(Object payload) {
        BookingCancelledEvent event = asBookingCancelled(payload);
        if (event == null || event.bookingId() == null) return;

        List<Ticket> validTickets = ticketRepository.findByBookingIdAndStatus(
                event.bookingId(), TicketStatus.VALID);
        for (Ticket t : validTickets) {
            t.setStatus(TicketStatus.CANCELLED);
            ticketRepository.save(t);
            ticketService.publishTicketCancelled(t);
        }
        log.info("booking.cancelled bookingId={} cancelledTickets={}", event.bookingId(), validTickets.size());
        mongoEventLogger.onEvent("SAGA_BOOKING_CANCELLED",
                Map.of("bookingId", event.bookingId(),
                       "cancelledCount", validTickets.size(),
                       "reason", event.reason() == null ? "" : event.reason()));
    }

    // Jackson converter deserializes record-typed payloads to LinkedHashMap unless the
    // listener parameter is the exact record type. Normalize both shapes here.
    @SuppressWarnings("unchecked")
    private BookingPlacedEvent asBookingPlaced(Object payload) {
        if (payload instanceof BookingPlacedEvent e) return e;
        if (payload instanceof Map<?, ?> m) {
            Map<String, Object> map = (Map<String, Object>) m;
            return new BookingPlacedEvent(toLong(map.get("bookingId")),
                    toLong(map.get("userId")), toLong(map.get("eventId")));
        }
        log.warn("Unsupported booking.placed payload type {}", payload == null ? "null" : payload.getClass());
        return null;
    }

    @SuppressWarnings("unchecked")
    private BookingCompletedEvent asBookingCompleted(Object payload) {
        if (payload instanceof BookingCompletedEvent e) return e;
        if (payload instanceof Map<?, ?> m) {
            Map<String, Object> map = (Map<String, Object>) m;
            Object amount = map.get("totalAmount");
            java.math.BigDecimal totalAmount = amount instanceof Number n ? java.math.BigDecimal.valueOf(n.doubleValue()) : java.math.BigDecimal.ZERO;
            return new BookingCompletedEvent(toLong(map.get("bookingId")),
                    toLong(map.get("userId")), toLong(map.get("eventId")), totalAmount);
        }
        log.warn("Unsupported booking.completed payload type {}", payload == null ? "null" : payload.getClass());
        return null;
    }

    @SuppressWarnings("unchecked")
    private BookingCancelledEvent asBookingCancelled(Object payload) {
        if (payload instanceof BookingCancelledEvent e) return e;
        if (payload instanceof Map<?, ?> m) {
            Map<String, Object> map = (Map<String, Object>) m;
            return new BookingCancelledEvent(toLong(map.get("bookingId")),
                    toLong(map.get("userId")), toLong(map.get("eventId")),
                    (String) map.get("reason"));
        }
        log.warn("Unsupported booking.cancelled payload type {}", payload == null ? "null" : payload.getClass());
        return null;
    }

    private static Long toLong(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        try { return Long.parseLong(v.toString()); } catch (NumberFormatException e) { return null; }
    }
}
