package com.team23.eventticketing.event.messaging.consumers;

import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.contracts.events.BookingPlacedEvent;
import com.team23.eventticketing.event.service.EventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class BookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingEventConsumer.class);
    private final EventService eventService;

    public BookingEventConsumer(EventService eventService) {
        this.eventService = eventService;
    }

    @RabbitListener(queues = "event.booking.saga-listener")
    public void onBookingPlaced(BookingPlacedEvent event) {
        try {
            log.info("Received booking.placed for bookingId: {}", event.bookingId());
            eventService.handleBookingPlaced(event);
        } catch (Exception e) {
            log.error("Failed to process booking.placed for bookingId: {}", event.bookingId(), e);
            throw e; // Rethrow to trigger DLQ routing
        }
    }

    @RabbitListener(queues = "event.booking.saga-listener")
    public void onBookingCompleted(BookingCompletedEvent event) {
        try {
            log.info("Received booking.completed for bookingId: {}", event.bookingId());
            eventService.handleBookingCompleted(event);
        } catch (Exception e) {
            log.error("Failed to process booking.completed for bookingId: {}", event.bookingId(), e);
            throw e;
        }
    }

    @RabbitListener(queues = "event.booking.saga-listener")
    public void onBookingCancelled(BookingCancelledEvent event) {
        try {
            log.info("Received booking.cancelled for bookingId: {}", event.bookingId());
            eventService.handleBookingCancelled(event);
        } catch (Exception e) {
            log.error("Failed to process booking.cancelled for bookingId: {}", event.bookingId(), e);
            throw e;
        }
    }
}