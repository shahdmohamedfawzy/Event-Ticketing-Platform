package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.adapter.BookingAnalyticsObjectArrayAdapter;
import com.team23.eventticketing.booking.config.CacheUtils;
import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingItem;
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
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingServiceObserverTest {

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

        // Replace the auto-registered MongoEventLogger with a recording double so we can
        // observe notifications without standing up a real Mongo.
        service.unregister(mongoEventLogger);
        recorder = new RecordingObserver();
        service.register(recorder);
    }

    @Test
    void createBookingNotifiesBookingCreated() {
        Booking input = bookingWithStatus(BookingStatus.PENDING);
        Booking saved = bookingWithStatus(BookingStatus.PENDING);
        saved.setId(101L);
        saved.setUserId(7L);
        saved.setEventId(42L);
        when(bookingRepository.save(any(Booking.class))).thenReturn(saved);

        service.createBooking(input);

        recorder.assertSingle("BOOKING_CREATED");
        assertEquals(101L, recorder.lastPayload.get("bookingId"));
        assertEquals(7L, recorder.lastPayload.get("userId"));
        assertEquals(42L, recorder.lastPayload.get("eventId"));
        assertEquals("PENDING", recorder.lastPayload.get("status"));
    }

    @Test
    void updateBookingNotifiesBookingUpdated() {
        Booking existing = bookingWithStatus(BookingStatus.PENDING);
        existing.setId(7L);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking patch = new Booking();
        patch.setStatus(BookingStatus.CONFIRMED);

        service.updateBooking(7L, patch);

        recorder.assertSingle("BOOKING_UPDATED");
        assertEquals(7L, recorder.lastPayload.get("bookingId"));
        assertEquals("CONFIRMED", recorder.lastPayload.get("status"));
    }

    @Test
    void deleteBookingNotifiesBookingDeleted() {
        service.deleteBooking(99L);

        recorder.assertSingle("BOOKING_DELETED");
        assertEquals(99L, recorder.lastPayload.get("bookingId"));
    }

    @Test
    void confirmBookingNotifiesBookingConfirmed() {
        Booking pending = bookingWithStatus(BookingStatus.PENDING);
        pending.setId(11L);
        when(bookingRepository.findById(11L)).thenReturn(Optional.of(pending));
        EventDTO event = new EventDTO();
        event.setStatus("UPCOMING");
        when(eventClient.getEvent(33L)).thenReturn(event);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.confirmBooking(11L, 33L);

        recorder.assertSingle("BOOKING_CONFIRMED");
        assertEquals(11L, recorder.lastPayload.get("bookingId"));
        assertEquals(33L, recorder.lastPayload.get("eventId"));
    }

    @Test
    void completeBookingNotifiesBookingCompleted() {
        Booking checkedIn = bookingWithStatus(BookingStatus.CHECKED_IN);
        checkedIn.setId(55L);
        checkedIn.setTotalAmount(250.0);
        when(sagaTriggerService.completeBooking(55L)).thenReturn(checkedIn);

        service.completeBooking(55L);

        recorder.assertSingle("BOOKING_COMPLETED");
        assertEquals(55L, recorder.lastPayload.get("bookingId"));
        assertEquals(250.0, recorder.lastPayload.get("totalAmount"));
    }

    @Test
    void cancelBookingNotifiesBookingCancelled() {
        Booking pending = bookingWithStatus(BookingStatus.PENDING);
        pending.setId(8L);
        when(bookingRepository.findById(8L)).thenReturn(Optional.of(pending));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.cancelBooking(8L);

        recorder.assertSingle("BOOKING_CANCELLED");
        assertEquals(8L, recorder.lastPayload.get("bookingId"));
    }

    @Test
    void addItemsToBookingNotifiesItemsAdded() {
        Booking pending = bookingWithStatus(BookingStatus.PENDING);
        pending.setId(21L);
        pending.setBookingItems(new ArrayList<BookingItem>());
        when(bookingRepository.findById(21L)).thenReturn(Optional.of(pending));
        when(bookingItemRepository.findMaxEventOrder(21L)).thenReturn(0);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingItemRequest req = new BookingItemRequest();
        req.setSessionId(1L);
        req.setSessionTitle("Opening");
        req.setQuantity(2);
        req.setUnitPrice(100.0);

        service.addItemsToBooking(21L, List.of(req));

        recorder.assertSingle("ITEMS_ADDED");
        assertEquals(21L, recorder.lastPayload.get("bookingId"));
        assertEquals(1, recorder.lastPayload.get("itemCount"));
    }

    @Test
    void confirmBookingFailureDoesNotNotify() {
        // §3.3 implicit: notify only on successful state change.
        Booking completed = bookingWithStatus(BookingStatus.COMPLETED);
        completed.setId(11L);
        when(bookingRepository.findById(11L)).thenReturn(Optional.of(completed));

        assertThrows(ResponseStatusException.class, () -> service.confirmBooking(11L, 33L));

        assertEquals(0, recorder.calls.size(), "no notify when guard fails");
    }

    @Test
    void unregisterStopsNotifications() {
        // §3.3 test (g): unregister observer → write produces no event.
        service.unregister(recorder);

        service.deleteBooking(1L);

        assertEquals(0, recorder.calls.size());
    }

    private Booking bookingWithStatus(BookingStatus status) {
        Booking b = new Booking();
        b.setStatus(status);
        return b;
    }

    private static final class RecordingObserver implements EntityObserver {
        final List<String> calls = new ArrayList<>();
        @SuppressWarnings("unchecked")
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
                    "expected action " + expectedAction + " but got " + calls);
        }
    }
}
