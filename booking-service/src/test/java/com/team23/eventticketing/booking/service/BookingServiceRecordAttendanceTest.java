package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.adapter.BookingAnalyticsObjectArrayAdapter;
import com.team23.eventticketing.booking.config.CacheUtils;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.observer.EntityObserver;
import com.team23.eventticketing.booking.observer.MongoEventLogger;
import com.team23.eventticketing.booking.repository.AttendanceGraphClient;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import com.team23.eventticketing.booking.repository.UserNodeRepository;
import com.team23.eventticketing.booking.messaging.publishers.BookingEventPublisher;
import com.team23.eventticketing.booking.saga.SagaTriggerService;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.UserDTO;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Mirrors the §10.3.2 S3-F11 spec scenarios with isolated unit tests.
 * Avoids Spring context boot — repos and graph are mocked, the BookingService
 * is constructed directly with the mocks injected.
 */
class BookingServiceRecordAttendanceTest {

    private BookingRepository bookingRepository;
    private BookingItemRepository bookingItemRepository;
    private MongoEventLogger mongoEventLogger;
    private BookingAnalyticsObjectArrayAdapter analyticsAdapter;
    private UserNodeRepository userNodeRepository;
    private AttendanceGraphClient attendanceGraphClient;
    private CacheUtils cacheUtils;
    private SagaTriggerService sagaTriggerService;
    private BookingEventPublisher bookingEventPublisher;
    private EventServiceClient eventClient;
    private UserServiceClient userClient;
    private RecordingObserver recorder;
    private BookingService service;

    @BeforeEach
    void setUp() {
        bookingRepository = mock(BookingRepository.class);
        bookingItemRepository = mock(BookingItemRepository.class);
        mongoEventLogger = mock(MongoEventLogger.class);
        analyticsAdapter = mock(BookingAnalyticsObjectArrayAdapter.class);
        userNodeRepository = mock(UserNodeRepository.class);
        attendanceGraphClient = mock(AttendanceGraphClient.class);
        cacheUtils = mock(CacheUtils.class);
        sagaTriggerService = mock(SagaTriggerService.class);
        bookingEventPublisher = mock(BookingEventPublisher.class);
        eventClient = mock(EventServiceClient.class);
        userClient = mock(UserServiceClient.class);

        service = new BookingService(bookingRepository, bookingItemRepository,
                mongoEventLogger, analyticsAdapter, userNodeRepository, attendanceGraphClient,
                cacheUtils, sagaTriggerService, bookingEventPublisher, eventClient, userClient);

        service.unregister(mongoEventLogger);
        recorder = new RecordingObserver();
        service.register(recorder);
    }

    @Test
    void happyPathRecordsAttendanceNotifiesObserverAndInvalidatesCaches() {
        Booking completed = bookingWith(101L, 7L, 42L, BookingStatus.COMPLETED);
        when(bookingRepository.findById(101L)).thenReturn(Optional.of(completed));
        when(attendanceGraphClient.isBookingRecorded(101L)).thenReturn(false);
        UserDTO user = new UserDTO();
        user.setId(7L);
        user.setName("Khaled");
        EventDTO event = new EventDTO();
        event.setId(42L);
        event.setName("Cairo Jazz");
        event.setCategory("CONCERT");
        when(userClient.getUser(7L)).thenReturn(user);
        when(eventClient.getEvent(42L)).thenReturn(event);

        Map<String, Object> result = service.recordAttendance(101L);

        assertEquals("RECORDED", result.get("status"));
        assertEquals(101L, result.get("bookingId"));
        assertEquals(7L, result.get("userId"));
        assertEquals(42L, result.get("eventId"));

        // Graph upsert called once with the right args
        verify(attendanceGraphClient).upsertAttendance(
                eq(7L), eq("Khaled"), eq(42L), eq("Cairo Jazz"), eq("CONCERT"),
                eq(101L), any(LocalDateTime.class));

        // Observer notified with INTERACTION_RECORDED + required details
        recorder.assertSingle("INTERACTION_RECORDED");
        assertEquals(101L, recorder.lastPayload.get("bookingId"));
        assertEquals(7L, recorder.lastPayload.get("userId"));
        assertEquals(42L, recorder.lastPayload.get("eventId"));

        // §4.4.4 invalidations
        verify(cacheUtils).evictByPattern("booking-service::S3-F12::*");
        verify(cacheUtils).evictByPattern("booking-service::S3-F10::*");
    }

    @Test
    void idempotentRepeatShortCircuitsWithoutMutationOrNotifyOrInvalidation() {
        // §10.3.2 step b in test scenarios: second call → 200, attendanceCount unchanged,
        // NO additional INTERACTION_RECORDED document.
        Booking completed = bookingWith(101L, 7L, 42L, BookingStatus.COMPLETED);
        when(bookingRepository.findById(101L)).thenReturn(Optional.of(completed));
        when(attendanceGraphClient.isBookingRecorded(101L)).thenReturn(true);

        Map<String, Object> result = service.recordAttendance(101L);

        assertEquals("ALREADY_RECORDED", result.get("status"));
        assertEquals(101L, result.get("bookingId"));

        verify(attendanceGraphClient, never()).upsertAttendance(
                anyLong(), anyString(), anyLong(), anyString(), anyString(),
                anyLong(), any(LocalDateTime.class));
        assertEquals(0, recorder.calls.size(), "no notify on idempotent path");
        verify(cacheUtils, never()).evictByPattern(anyString());
        // Cross-service Feign lookups must also not run on the idempotent path
        verify(userClient, never()).getUser(anyLong());
        verify(eventClient, never()).getEvent(anyLong());
    }

    @Test
    void missingBookingReturns404() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.recordAttendance(99L));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertEquals(0, recorder.calls.size());
        verify(cacheUtils, never()).evictByPattern(anyString());
    }

    @Test
    void nonCompletedBookingReturns400() {
        Booking confirmed = bookingWith(101L, 7L, 42L, BookingStatus.CONFIRMED);
        when(bookingRepository.findById(101L)).thenReturn(Optional.of(confirmed));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.recordAttendance(101L));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(0, recorder.calls.size());
        verify(attendanceGraphClient, never()).upsertAttendance(
                anyLong(), anyString(), anyLong(), anyString(), anyString(),
                anyLong(), any(LocalDateTime.class));
    }

    @Test
    void nullEventIdAfterIdempotencyPassReturns400() {
        Booking noEvent = bookingWith(101L, 7L, null, BookingStatus.COMPLETED);
        when(bookingRepository.findById(101L)).thenReturn(Optional.of(noEvent));
        when(attendanceGraphClient.isBookingRecorded(101L)).thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.recordAttendance(101L));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(0, recorder.calls.size());
        verify(attendanceGraphClient, never()).upsertAttendance(
                anyLong(), anyString(), anyLong(), anyString(), anyString(),
                anyLong(), any(LocalDateTime.class));
    }

    @Test
    void specOrderIdempotencyCheckedBeforeEventIdValidation() {
        // §10.3.2 spec order is: status check (c) → idempotency (d) → eventId (e).
        // If a COMPLETED booking has null eventId BUT the bookingId is already
        // recorded, idempotency wins → 200 ALREADY_RECORDED, no eventId 400.
        Booking noEvent = bookingWith(101L, 7L, null, BookingStatus.COMPLETED);
        when(bookingRepository.findById(101L)).thenReturn(Optional.of(noEvent));
        when(attendanceGraphClient.isBookingRecorded(101L)).thenReturn(true);

        Map<String, Object> result = service.recordAttendance(101L);
        assertEquals("ALREADY_RECORDED", result.get("status"));
    }

    @Test
    void neo4jUnreachableReturns503() {
        Booking completed = bookingWith(101L, 7L, 42L, BookingStatus.COMPLETED);
        when(bookingRepository.findById(101L)).thenReturn(Optional.of(completed));
        when(attendanceGraphClient.isBookingRecorded(101L))
                .thenThrow(new RuntimeException("connection refused"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.recordAttendance(101L));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
        verify(attendanceGraphClient, never()).upsertAttendance(
                anyLong(), anyString(), anyLong(), anyString(), anyString(),
                anyLong(), any(LocalDateTime.class));
    }

    private Booking bookingWith(Long id, Long userId, Long eventId, BookingStatus status) {
        Booking b = new Booking();
        b.setId(id);
        b.setUserId(userId);
        b.setEventId(eventId);
        b.setStatus(status);
        return b;
    }

    private static final class RecordingObserver implements EntityObserver {
        final List<String> calls = new ArrayList<>();
        Map<String, Object> lastPayload;

        @Override
        public void onEvent(String eventType, Object payload) {
            calls.add(eventType);
            if (payload instanceof Map<?, ?> map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> typed = (Map<String, Object>) map;
                lastPayload = typed;
            }
        }

        void assertSingle(String expectedAction) {
            assertEquals(1, calls.size(), "expected exactly one notify");
            assertTrue(calls.contains(expectedAction),
                    "expected " + expectedAction + " but got " + calls);
        }
    }
}
