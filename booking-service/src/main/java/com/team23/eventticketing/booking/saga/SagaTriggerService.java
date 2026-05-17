package com.team23.eventticketing.booking.saga;

import com.team23.eventticketing.booking.messaging.publishers.BookingEventPublisher;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.UserDTO;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.TicketServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@Service
public class SagaTriggerService {

    private static final Logger log = LoggerFactory.getLogger(SagaTriggerService.class);

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final EventServiceClient eventClient;
    private final UserServiceClient userClient;
    private final TicketServiceClient ticketClient;
    private final BookingEventPublisher publisher;

    public SagaTriggerService(BookingRepository bookingRepository,
                              BookingItemRepository bookingItemRepository,
                              EventServiceClient eventClient,
                              UserServiceClient userClient,
                              TicketServiceClient ticketClient,
                              BookingEventPublisher publisher) {
        this.bookingRepository = bookingRepository;
        this.bookingItemRepository = bookingItemRepository;
        this.eventClient = eventClient;
        this.userClient = userClient;
        this.ticketClient = ticketClient;
        this.publisher = publisher;
    }

    @Transactional
    public Booking completeBooking(Long id) {
        MDC.put("bookingId", String.valueOf(id));
        try {
            // 1. Load booking → 404 (no Feign pre-checks issued for missing booking)
            Booking booking = bookingRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Booking not found with id: " + id));

            // 2. Validate CHECKED_IN → 400
            if (booking.getStatus() != BookingStatus.CHECKED_IN) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Can only complete a CHECKED_IN booking (was " + booking.getStatus() + ")");
            }

            Long userId = booking.getUserId();
            Long eventId = booking.getEventId();
            MDC.put("userId", String.valueOf(userId));
            MDC.put("eventId", String.valueOf(eventId));

            // 3. Compute totalAmount if unset (sum of items.quantity × unitPrice)
            if (booking.getTotalAmount() == null || booking.getTotalAmount() == 0) {
                List<BookingItem> items = bookingItemRepository.findByBookingId(id);
                double total = 0;
                for (BookingItem item : items) {
                    total += item.getQuantity() * item.getUnitPrice();
                }
                booking.setTotalAmount(total);
            }

            // 4a. Feign → event-service: status must be ONGOING or COMPLETED
            EventDTO event = callEventService(eventId);
            String eventStatus = event.getStatus();
            if (!"ONGOING".equals(eventStatus) && !"COMPLETED".equals(eventStatus)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "event has not yet occurred or was cancelled (status=" + eventStatus + ")");
            }

            // 4b. Feign → user-service: status must be ACTIVE
            UserDTO user = callUserService(userId);
            if (!"ACTIVE".equals(user.getStatus())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "user is not active (status=" + user.getStatus() + ")");
            }

            // 4c. Feign → ticket-service: used-count must be ≥ 1
            int usedCount = callTicketService(id);
            if (usedCount < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "no attendance recorded for this booking");
            }

            // 5. Mark COMPLETING, save (idempotent transition)
            BookingStatus previous = booking.getStatus();
            booking.setStatus(BookingStatus.COMPLETING);
            Booking saved = bookingRepository.save(booking);
            log.info("Booking {} transitioning {} → {}", id, previous, BookingStatus.COMPLETING);
            log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());

            // 6. Publish booking.completed (fan-out to S1/S2/S4/S5)
            BigDecimal totalAmount = saved.getTotalAmount() == null
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(saved.getTotalAmount());
            publisher.publishBookingCompleted(new BookingCompletedEvent(
                    saved.getId(), saved.getUserId(), saved.getEventId(), totalAmount));

            return saved;
        } finally {
            MDC.remove("bookingId");
            MDC.remove("userId");
            MDC.remove("eventId");
        }
    }

    private EventDTO callEventService(Long eventId) {
        log.info("Calling event-service.getEvent with eventId={}", eventId);
        try {
            EventDTO event = eventClient.getEvent(eventId);
            log.info("event-service.getEvent returned successfully");
            return event;
        } catch (FeignException.NotFound e) {
            log.warn("Feign call to event-service failed: event {} not found", eventId);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "event not found for booking (eventId=" + eventId + ")");
        } catch (FeignException e) {
            log.warn("Feign call to event-service failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Event service temporarily unavailable");
        }
    }

    private UserDTO callUserService(Long userId) {
        log.info("Calling user-service.getUser with userId={}", userId);
        try {
            UserDTO user = userClient.getUser(userId);
            log.info("user-service.getUser returned successfully");
            return user;
        } catch (FeignException.NotFound e) {
            log.warn("Feign call to user-service failed: user {} not found", userId);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "user not found for booking (userId=" + userId + ")");
        } catch (FeignException e) {
            log.warn("Feign call to user-service failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "User service temporarily unavailable");
        }
    }

    private int callTicketService(Long bookingId) {
        log.info("Calling ticket-service.getUsedTicketCount with bookingId={}", bookingId);
        try {
            com.team23.eventticketing.contracts.dto.UsedTicketCountDTO dto =
                    ticketClient.getUsedTicketCount(bookingId);
            int count = (dto == null || dto.getUsedCount() == null) ? 0 : dto.getUsedCount();
            log.info("ticket-service.getUsedTicketCount returned successfully (count={})", count);
            return count;
        } catch (FeignException.NotFound e) {
            // ticket-service may return 404 instead of 0 when no tickets exist for the
            // booking; treat as count=0 so the saga's "no attendance" guard fires
            // consistently with the explicit 0 case (spec §8.3 / §8.6 Scenario C).
            log.warn("ticket-service.getUsedTicketCount returned 404 for booking {}; treating as count=0", bookingId);
            return 0;
        } catch (FeignException e) {
            log.warn("Feign call to ticket-service failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Ticket service temporarily unavailable");
        }
    }
}
