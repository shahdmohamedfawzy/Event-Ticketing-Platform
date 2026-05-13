package com.team23.eventticketing.user.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.user.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.user.model.ProcessedEvent;
import com.team23.eventticketing.user.model.UserStats;
import com.team23.eventticketing.user.repository.ProcessedEventRepository;
import com.team23.eventticketing.user.repository.UserStatsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingEventConsumer.class);

    private final ProcessedEventRepository processedEventRepository;
    private final UserStatsRepository userStatsRepository;
    private final ObjectMapper objectMapper;

    public BookingEventConsumer(
            ProcessedEventRepository processedEventRepository,
            UserStatsRepository userStatsRepository,
            ObjectMapper objectMapper
    ) {
        this.processedEventRepository = processedEventRepository;
        this.userStatsRepository = userStatsRepository;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = RabbitMQConfig.BOOKING_SAGA_QUEUE)
    @Transactional
    public void handleBookingEvent(Message message) {
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        log.info("Consumed RabbitMQ event routingKey={}", routingKey);

        try {
            if (RabbitMQConfig.BOOKING_COMPLETED_KEY.equals(routingKey)) {
                BookingCompletedEvent event = objectMapper.readValue(
                        message.getBody(),
                        BookingCompletedEvent.class
                );
                handleBookingCompleted(event);
                return;
            }

            if (RabbitMQConfig.BOOKING_CANCELLED_KEY.equals(routingKey)) {
                BookingCancelledEvent event = objectMapper.readValue(
                        message.getBody(),
                        BookingCancelledEvent.class
                );
                handleBookingCancelled(event);
                return;
            }

            log.warn("Ignoring unsupported booking event routingKey={}", routingKey);

        } catch (Exception e) {
            log.error("Failed to consume booking event routingKey={}", routingKey, e);
            throw new RuntimeException(e);
        }
    }

    private void handleBookingCompleted(BookingCompletedEvent event) {
        String eventId = "booking.completed:" + event.bookingId();

        if (processedEventRepository.existsByEventId(eventId)) {
            log.info("Skipping duplicate booking.completed eventId={}", eventId);
            return;
        }

        UserStats stats = userStatsRepository
                .findById(event.userId())
                .orElse(new UserStats(event.userId()));

        java.math.BigDecimal amount = event.totalAmount() == null
                ? java.math.BigDecimal.ZERO
                : java.math.BigDecimal.valueOf(event.totalAmount());

        stats.setCompletedBookings(stats.getCompletedBookings() + 1);
        stats.setTotalSpent(stats.getTotalSpent().add(amount));

        userStatsRepository.save(stats);
        processedEventRepository.save(new ProcessedEvent(eventId));

        log.info(
                "Processed booking.completed bookingId={} userId={} totalAmount={}",
                event.bookingId(),
                event.userId(),
                amount
        );
    }

    private void handleBookingCancelled(BookingCancelledEvent event) {
        String eventId = "booking.cancelled:" + event.bookingId();

        if (processedEventRepository.existsByEventId(eventId)) {
            log.info("Skipping duplicate booking.cancelled eventId={}", eventId);
            return;
        }

        UserStats stats = userStatsRepository
                .findById(event.userId())
                .orElse(new UserStats(event.userId()));

        stats.setCancelledBookings(stats.getCancelledBookings() + 1);

        userStatsRepository.save(stats);
        processedEventRepository.save(new ProcessedEvent(eventId));

        log.info(
                "Processed booking.cancelled bookingId={} userId={} reason={}",
                event.bookingId(),
                event.userId(),
                event.reason()
        );
    }


}