package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class CrossServiceWriter {

    private final RabbitTemplate rabbitTemplate;

    public CrossServiceWriter(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void createPendingTicketSale(Long bookingId, Long userId, Double amount) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.BOOKING_EXCHANGE,
                RabbitMQConfig.BOOKING_COMPLETED_KEY,
                new BookingCompletedEvent(bookingId, userId, null, amount)
        );
    }

    public void cancelValidTickets(Long bookingId) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.BOOKING_EXCHANGE,
                RabbitMQConfig.BOOKING_CANCELLED_KEY,
                new BookingCancelledEvent(bookingId, null, null, "booking cancelled")
        );
    }
}
