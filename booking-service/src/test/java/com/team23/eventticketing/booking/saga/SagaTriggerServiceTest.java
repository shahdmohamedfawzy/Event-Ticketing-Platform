package com.team23.eventticketing.booking.saga;

import com.team23.eventticketing.booking.messaging.publishers.BookingEventPublisher;
import com.team23.eventticketing.booking.model.*;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.UserDTO;
import com.team23.eventticketing.contracts.dto.UsedTicketCountDTO;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.TicketServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import feign.FeignException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;

/**
 * Saga Trigger Service Tests: Key scenarios A (happy path), B (pre-sage check), C (pre-check failures)
 *
 * Tests verify the booking completion saga trigger logic from M3 §8.3 and §8.6.
 * SagaTriggerService.completeBooking() validates pre-conditions via Feign calls,
 * then publishes booking.completed event to RabbitMQ.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Saga Trigger Service - Unit Tests")
class SagaTriggerServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private BookingItemRepository bookingItemRepository;

    @Mock
    private EventServiceClient eventServiceClient;

    @Mock
    private UserServiceClient userServiceClient;

    @Mock
    private TicketServiceClient ticketServiceClient;

    @Mock
    private BookingEventPublisher publisher;

    @InjectMocks
    private SagaTriggerService sagaTriggerService;

    /**
     * Scenario A: Happy Path - All Checks Pass
     *
     * Booking status → COMPLETING, all Feign calls succeed, event published.
     */
    @Test
    @DisplayName("Scenario A: Happy Path - Saga Trigger Succeeds")
    void scenarioA_happyPath() {
        Booking booking = createBooking(10L, 1L, 5L, BookingStatus.CHECKED_IN, 800.0);
        lenient().when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));
        lenient().when(bookingItemRepository.findByBookingId(10L)).thenReturn(createBookingItems(booking));
        lenient().when(bookingRepository.save(any())).thenAnswer(i -> i.getArguments()[0]);

        EventDTO event = createEvent(5L, "ONGOING");
        lenient().when(eventServiceClient.getEvent(5L)).thenReturn(event);

        UserDTO user = createUser(1L, "ACTIVE");
        lenient().when(userServiceClient.getUser(1L)).thenReturn(user);

        lenient().when(ticketServiceClient.getUsedTicketCount(10L))
                .thenReturn(createTicketCountDTO(3));

        Booking result = sagaTriggerService.completeBooking(10L);

        assertNotNull(result);
        assertEquals(BookingStatus.COMPLETING, result.getStatus());
        assertEquals(5L, result.getEventId());
        assertEquals(1L, result.getUserId());
    }

    /**
     * Scenario B: Pre-Saga Check - Event Status Boundary
     *
     * Verifies event in COMPLETED status (boundary case) is accepted.
     */
    @Test
    @DisplayName("Scenario B: Event Status COMPLETED (Boundary) Accepted")
    void scenarioB_eventCompletedAccepted() {
        Booking booking = createBooking(11L, 2L, 6L, BookingStatus.CHECKED_IN, 500.0);
        lenient().when(bookingRepository.findById(11L)).thenReturn(Optional.of(booking));
        lenient().when(bookingItemRepository.findByBookingId(11L)).thenReturn(createBookingItems(booking));
        lenient().when(bookingRepository.save(any())).thenAnswer(i -> i.getArguments()[0]);

        EventDTO event = createEvent(6L, "COMPLETED");
        lenient().when(eventServiceClient.getEvent(6L)).thenReturn(event);

        UserDTO user = createUser(2L, "ACTIVE");
        lenient().when(userServiceClient.getUser(2L)).thenReturn(user);

        lenient().when(ticketServiceClient.getUsedTicketCount(11L)).thenReturn(createTicketCountDTO(5));

        Booking result = sagaTriggerService.completeBooking(11L);
        assertEquals(BookingStatus.COMPLETING, result.getStatus());
    }

    /**
     * Scenario C: Pre-Check Failure - No Attendance Recorded
     *
     * Booking CHECKED_IN but no tickets issued (used-count=0) → 400.
     */
    @Test
    @DisplayName("Scenario C: Pre-Check Failure - No Attendance")
    void scenarioC_preCheckFailure_noAttendance() {
        Booking booking = createBooking(12L, 3L, 7L, BookingStatus.CHECKED_IN, 300.0);
        lenient().when(bookingRepository.findById(12L)).thenReturn(Optional.of(booking));
        lenient().when(bookingItemRepository.findByBookingId(12L)).thenReturn(createBookingItems(booking));

        EventDTO event = createEvent(7L, "ONGOING");
        lenient().when(eventServiceClient.getEvent(7L)).thenReturn(event);

        UserDTO user = createUser(3L, "ACTIVE");
        lenient().when(userServiceClient.getUser(3L)).thenReturn(user);

        lenient().when(ticketServiceClient.getUsedTicketCount(12L)).thenReturn(createTicketCountDTO(0));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            sagaTriggerService.completeBooking(12L);
        });

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("no attendance recorded"));
    }

    /**
     * Pre-Check Failure: Event Status Invalid
     */
    @Test
    @DisplayName("Scenario C Variant: Pre-Check Failure - Event Status UPCOMING")
    void scenarioC_preCheckFailure_eventStatus() {
        Booking booking = createBooking(13L, 4L, 8L, BookingStatus.CHECKED_IN, 200.0);
        lenient().when(bookingRepository.findById(13L)).thenReturn(Optional.of(booking));

        EventDTO event = createEvent(8L, "UPCOMING");
        lenient().when(eventServiceClient.getEvent(8L)).thenReturn(event);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            sagaTriggerService.completeBooking(13L);
        });

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("has not yet occurred or was cancelled"));
    }

    /**
     * Pre-Check Failure: User Not Active
     */
    @Test
    @DisplayName("Pre-Check Failure - User DEACTIVATED")
    void preCheckFailure_userDeactivated() {
        Booking booking = createBooking(14L, 5L, 9L, BookingStatus.CHECKED_IN, 150.0);
        lenient().when(bookingRepository.findById(14L)).thenReturn(Optional.of(booking));

        EventDTO event = createEvent(9L, "ONGOING");
        lenient().when(eventServiceClient.getEvent(9L)).thenReturn(event);

        UserDTO user = createUser(5L, "DEACTIVATED");
        lenient().when(userServiceClient.getUser(5L)).thenReturn(user);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            sagaTriggerService.completeBooking(14L);
        });

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("user is not active"));
    }

    /**
     * Pre-Check Failure: Booking Not Found
     */
    @Test
    @DisplayName("Pre-Check Failure - Booking Not Found")
    void preCheckFailure_bookingNotFound() {
        lenient().when(bookingRepository.findById(999L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            sagaTriggerService.completeBooking(999L);
        });

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    /**
     * Pre-Check Failure: Booking Not in CHECKED_IN Status
     */
    @Test
    @DisplayName("Pre-Check Failure - Wrong Booking Status")
    void preCheckFailure_wrongStatus() {
        Booking booking = createBooking(15L, 6L, 10L, BookingStatus.CONFIRMED, 100.0);
        lenient().when(bookingRepository.findById(15L)).thenReturn(Optional.of(booking));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            sagaTriggerService.completeBooking(15L);
        });

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Can only complete a CHECKED_IN booking"));
    }

    /**
     * Feign Failure: Event Service Communication Error
     *
     * Note: SagaTriggerService wraps FeignExceptions but other RuntimeExceptions
     * are allowed to propagate (as per M3 spec error handling).
     */
    @Test
    @DisplayName("Feign Error - Event Service Down")
    void feignError_eventServiceError() {
        Booking booking = createBooking(21L, 8L, 12L, BookingStatus.CHECKED_IN, 300.0);
        lenient().when(bookingRepository.findById(21L)).thenReturn(Optional.of(booking));
        lenient().doThrow(new RuntimeException("Event service unavailable"))
                .when(eventServiceClient).getEvent(anyLong());

        // SagaTriggerService doesn't catch generic RuntimeExceptions;
        // they propagate as-is (wrapped exceptions are only for FeignException)
        assertThrows(RuntimeException.class, () -> {
            sagaTriggerService.completeBooking(21L);
        });
    }

    // ==================== Test Helpers ====================

    private Booking createBooking(Long id, Long userId, Long eventId, BookingStatus status, double totalAmount) {
        Booking booking = new Booking();
        booking.setId(id);
        booking.setUserId(userId);
        booking.setEventId(eventId);
        booking.setStatus(status);
        booking.setTotalAmount(totalAmount);
        booking.setContactEmail("test@example.com");
        booking.setBookingDate(LocalDateTime.now());
        return booking;
    }

    private java.util.List<BookingItem> createBookingItems(Booking booking) {
        BookingItem item1 = new BookingItem();
        item1.setEventOrder(1);
        item1.setSessionId(1L);
        item1.setSessionTitle("Session 1");
        item1.setQuantity(2);
        item1.setUnitPrice(250.0);
        item1.setStatus(BookingItemStatus.RESERVED);

        BookingItem item2 = new BookingItem();
        item2.setEventOrder(2);
        item2.setSessionId(2L);
        item2.setSessionTitle("Session 2");
        item2.setQuantity(3);
        item2.setUnitPrice(100.0);
        item2.setStatus(BookingItemStatus.RESERVED);

        return java.util.Arrays.asList(item1, item2);
    }

    private EventDTO createEvent(Long id, String status) {
        EventDTO event = new EventDTO();
        event.setId(id);
        event.setName("Test Event");
        event.setStatus(status);
        return event;
    }

    private UserDTO createUser(Long id, String status) {
        UserDTO user = new UserDTO();
        user.setId(id);
        user.setStatus(status);
        return user;
    }

    private UsedTicketCountDTO createTicketCountDTO(int usedCount) {
        UsedTicketCountDTO dto = new UsedTicketCountDTO();
        dto.setUsedCount(usedCount);
        return dto;
    }
}
