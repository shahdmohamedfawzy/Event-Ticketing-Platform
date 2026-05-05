package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.config.CacheUtils;
import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.model.BookingItemStatus;
import com.team23.eventticketing.booking.observer.EntityObserver;
import com.team23.eventticketing.booking.observer.MongoEventLogger;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingItemServiceObserverTest {

    private BookingItemRepository bookingItemRepository;
    private BookingRepository bookingRepository;
    private MongoEventLogger mongoEventLogger;
    private CacheUtils cacheUtils;
    private RecordingObserver recorder;
    private BookingItemService service;

    @BeforeEach
    void setUp() {
        bookingItemRepository = mock(BookingItemRepository.class);
        bookingRepository = mock(BookingRepository.class);
        mongoEventLogger = mock(MongoEventLogger.class);
        cacheUtils = mock(CacheUtils.class);

        service = new BookingItemService(bookingItemRepository, bookingRepository, mongoEventLogger, cacheUtils);

        service.unregister(mongoEventLogger);
        recorder = new RecordingObserver();
        service.register(recorder);
    }

    @Test
    void createBookingItemNotifiesBookingItemCreated() {
        Booking parent = new Booking();
        parent.setId(7L);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(parent));
        when(bookingItemRepository.findMaxEventOrder(7L)).thenReturn(2);
        when(bookingItemRepository.save(any(BookingItem.class))).thenAnswer(inv -> {
            BookingItem item = inv.getArgument(0);
            item.setId(99L);
            return item;
        });

        BookingItemRequest req = new BookingItemRequest();
        req.setBookingId(7L);
        req.setSessionId(1L);
        req.setSessionTitle("Sess");
        req.setQuantity(1);
        req.setUnitPrice(50.0);

        service.createBookingItem(req);

        recorder.assertSingle("BOOKING_ITEM_CREATED");
        assertEquals(7L, recorder.lastPayload.get("bookingId"));
        assertEquals(99L, recorder.lastPayload.get("itemId"));
    }

    @Test
    void updateBookingItemNotifiesBookingItemUpdated() {
        Booking parent = new Booking();
        parent.setId(11L);
        BookingItem existing = new BookingItem();
        existing.setId(33L);
        existing.setBooking(parent);
        existing.setStatus(BookingItemStatus.RESERVED);
        when(bookingItemRepository.findById(33L)).thenReturn(Optional.of(existing));
        when(bookingItemRepository.save(any(BookingItem.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingItem patch = new BookingItem();
        patch.setQuantity(5);
        service.updateBookingItem(33L, patch);

        recorder.assertSingle("BOOKING_ITEM_UPDATED");
        assertEquals(11L, recorder.lastPayload.get("bookingId"));
        assertEquals(33L, recorder.lastPayload.get("itemId"));
    }

    @Test
    void deleteExistingBookingItemNotifies() {
        Booking parent = new Booking();
        parent.setId(11L);
        BookingItem existing = new BookingItem();
        existing.setId(33L);
        existing.setBooking(parent);
        when(bookingItemRepository.findById(33L)).thenReturn(Optional.of(existing));

        service.deleteBookingItem(33L);

        recorder.assertSingle("BOOKING_ITEM_DELETED");
        assertEquals(11L, recorder.lastPayload.get("bookingId"));
        assertEquals(33L, recorder.lastPayload.get("itemId"));
    }

    @Test
    void deleteMissingBookingItemDoesNotNotify() {
        when(bookingItemRepository.findById(99L)).thenReturn(Optional.empty());

        service.deleteBookingItem(99L);

        assertEquals(0, recorder.calls.size(),
                "no notify when item to delete didn't exist (preserves M1 silent-delete behavior)");
    }

    @Test
    void unregisterStopsNotifications() {
        service.unregister(recorder);

        Booking parent = new Booking();
        parent.setId(11L);
        BookingItem existing = new BookingItem();
        existing.setId(33L);
        existing.setBooking(parent);
        when(bookingItemRepository.findById(33L)).thenReturn(Optional.of(existing));

        service.deleteBookingItem(33L);

        assertEquals(0, recorder.calls.size());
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
                    "expected action " + expectedAction + " but got " + calls);
        }
    }
}
