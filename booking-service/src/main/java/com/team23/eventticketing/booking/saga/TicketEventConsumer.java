package com.team23.eventticketing.booking.saga;

import com.team23.eventticketing.booking.observer.EntityObserver;
import com.team23.eventticketing.booking.observer.MongoEventLogger;
import com.team23.eventticketing.contracts.events.TicketIssuedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Audit-only consumer for ticket.issued. The booking-service does not mutate
 * booking state in response to ticket issuance; the M1 Mongo Observer chain is
 * reused to leave an audit trail in booking_events for later analytics.
 */
@Component
public class TicketEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TicketEventConsumer.class);

    private final EntityObserver mongoObserver;

    public TicketEventConsumer(MongoEventLogger mongoObserver) {
        this.mongoObserver = mongoObserver;
    }

    public void handleTicketIssued(TicketIssuedEvent event, String routingKey) {
        log.info("Consuming {} for booking={}, ticket={}", routingKey, event.bookingId(), event.ticketId());
        Map<String, Object> payload = new HashMap<>();
        payload.put("bookingId", event.bookingId());
        payload.put("ticketId", event.ticketId());
        payload.put("attendeeName", event.attendeeName());
        payload.put("ticketCode", event.ticketCode());
        try {
            mongoObserver.onEvent("TICKET_ISSUED_AUDIT", payload);
        } catch (RuntimeException e) {
            log.warn("Mongo audit for ticket.issued failed (soft): {}", e.getMessage());
        }
        log.info("Processed {} for booking={}", routingKey, event.bookingId());
    }
}
