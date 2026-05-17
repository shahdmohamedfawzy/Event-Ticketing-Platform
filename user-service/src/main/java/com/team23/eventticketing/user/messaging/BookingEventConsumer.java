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
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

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

        // Extract correlationId from RabbitMQ message header for MDC
        String correlationId = message.getMessageProperties()
                .getHeader("X-Correlation-ID") != null
                ? message.getMessageProperties().<String>getHeader("X-Correlation-ID")
                : "none";

        MDC.put("correlationId", correlationId);
        MDC.put("routingKey", routingKey);

        try {
            log.info("Consuming {} for {}={}", routingKey, "queue", RabbitMQConfig.BOOKING_SAGA_QUEUE);

            if (RabbitMQConfig.BOOKING_COMPLETED_KEY.equals(routingKey)) {
                BookingCompletedEvent event = objectMapper.readValue(
                        message.getBody(),
                        BookingCompletedEvent.class
                );
                MDC.put("userId", String.valueOf(event.userId()));
                handleBookingCompleted(event);
                return;
            }

            if (RabbitMQConfig.BOOKING_CANCELLED_KEY.equals(routingKey)) {
                BookingCancelledEvent event = objectMapper.readValue(
                        message.getBody(),
                        BookingCancelledEvent.class
                );
                MDC.put("userId", String.valueOf(event.userId()));
                handleBookingCancelled(event);
                return;
            }

            log.warn("Ignoring unsupported booking event routingKey={}", routingKey);

        } catch (Exception e) {
            log.error("Failed to process {}: {}", routingKey, e.getMessage());
            throw new RuntimeException(e);
        } finally {
            MDC.remove("correlationId");
            MDC.remove("routingKey");
            MDC.remove("userId");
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

        BigDecimal amount = event.totalAmount() == null || event.totalAmount().compareTo(BigDecimal.ZERO) < 0
                ? BigDecimal.ZERO
                : event.totalAmount();

        stats.setCompletedBookings(stats.getCompletedBookings() + 1);
        stats.setTotalSpent(stats.getTotalSpent().add(amount));

        userStatsRepository.save(stats);
        processedEventRepository.save(new ProcessedEvent(eventId));

        log.info("Processed {} for {}={}", RabbitMQConfig.BOOKING_COMPLETED_KEY, "bookingId", event.bookingId());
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

        // Reverse totalSpent if amount is available
        if (event.totalAmount() != null && event.totalAmount().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal newSpent = stats.getTotalSpent().subtract(event.totalAmount());
            // Floor at zero — totalSpent cannot be negative
            stats.setTotalSpent(newSpent.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : newSpent);
        }

        userStatsRepository.save(stats);
        processedEventRepository.save(new ProcessedEvent(eventId));

        log.info("Processed {} for {}={}", RabbitMQConfig.BOOKING_CANCELLED_KEY, "bookingId", event.bookingId());
    }
}
