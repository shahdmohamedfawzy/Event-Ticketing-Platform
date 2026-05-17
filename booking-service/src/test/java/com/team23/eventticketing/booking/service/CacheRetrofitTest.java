package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.adapter.BookingAnalyticsObjectArrayAdapter;
import com.team23.eventticketing.booking.config.CacheUtils;
import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.observer.MongoEventLogger;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import com.team23.eventticketing.booking.messaging.publishers.BookingEventPublisher;
import com.team23.eventticketing.booking.saga.SagaTriggerService;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.annotation.Cacheable;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the §4.4 / CC-3 cache retrofit on booking-service:
 *  - @Cacheable presence and key/cacheNames per §4.4.5 convention on each
 *    M1 read endpoint that must be cached (§4.4.1 + §4.4.2)
 *  - CacheUtils invalidation calls on each write per §4.4.4
 */
class CacheRetrofitTest {

    private BookingRepository bookingRepository;
    private BookingItemRepository bookingItemRepository;
    private MongoEventLogger mongoEventLogger;
    private BookingAnalyticsObjectArrayAdapter analyticsAdapter;
    private CacheUtils cacheUtils;
    private SagaTriggerService sagaTriggerService;
    private BookingEventPublisher bookingEventPublisher;
    private EventServiceClient eventClient;
    private UserServiceClient userClient;
    private BookingService bookingService;
    private BookingItemService bookingItemService;

    @BeforeEach
    void setUp() {
        bookingRepository = mock(BookingRepository.class);
        bookingItemRepository = mock(BookingItemRepository.class);
        mongoEventLogger = mock(MongoEventLogger.class);
        analyticsAdapter = mock(BookingAnalyticsObjectArrayAdapter.class);
        cacheUtils = mock(CacheUtils.class);
        sagaTriggerService = mock(SagaTriggerService.class);
        bookingEventPublisher = mock(BookingEventPublisher.class);
        eventClient = mock(EventServiceClient.class);
        userClient = mock(UserServiceClient.class);

        bookingService = new BookingService(bookingRepository, bookingItemRepository,
                mongoEventLogger, analyticsAdapter, null, null, cacheUtils,
                sagaTriggerService, bookingEventPublisher, eventClient, userClient);
        bookingItemService = new BookingItemService(bookingItemRepository, bookingRepository,
                mongoEventLogger, cacheUtils);
    }

    // ---------- §4.4.5 key convention — reflection ----------

    @Test
    void getBookingByIdHasCacheableWith15MinAndConventionKey() throws Exception {
        Cacheable c = annotationOf(BookingService.class, "getBookingById", Long.class);
        assertCacheConfig(c, "booking-15min", "'booking-service::booking::' + #id");
    }

    @Test
    void getBookingItemByIdHasCacheableWith15MinAndConventionKey() throws Exception {
        Cacheable c = annotationOf(BookingItemService.class, "getBookingItemById", Long.class);
        assertCacheConfig(c, "booking-15min", "'booking-service::booking-item::' + #id");
    }

    @Test
    void searchByStatusAndDateRangeHasCacheableForS3F1With5Min() throws Exception {
        Cacheable c = annotationOf(BookingService.class, "searchByStatusAndDateRange",
                String.class, LocalDateTime.class, LocalDateTime.class);
        assertEquals("booking-5min", c.cacheNames()[0]);
        assertTrue(c.key().contains("S3-F1"), "key must reference S3-F1");
        assertTrue(c.key().startsWith("'booking-service::S3-F1::"),
                "key must follow §4.4.5 convention");
    }

    @Test
    void getBookingCostEstimateHasCacheableForS3F3With5MinByBodyParams() throws Exception {
        // §4.4.1 special note: S3-F3 (POST estimate) is cached by request-body hash
        // with TTL 5 min — using the params as key components is functionally equivalent.
        Cacheable c = annotationOf(BookingService.class, "getBookingCostEstimate",
                Long.class, Integer.class, String.class);
        assertEquals("booking-5min", c.cacheNames()[0]);
        assertTrue(c.key().contains("S3-F3"));
        assertTrue(c.key().contains("#eventId") && c.key().contains("#ticketCount") && c.key().contains("#ticketTier"),
                "S3-F3 key should hash all body params");
    }

    @Test
    void filterByMetadataHasCacheableForS3F5With5Min() throws Exception {
        Cacheable c = annotationOf(BookingService.class, "filterByMetadata",
                String.class, String.class);
        assertEquals("booking-5min", c.cacheNames()[0]);
        assertTrue(c.key().contains("S3-F5"));
    }

    @Test
    void getAnalyticsHasCacheableForS3F6With10Min() throws Exception {
        Cacheable c = annotationOf(BookingService.class, "getAnalytics",
                LocalDateTime.class, LocalDateTime.class);
        assertEquals("booking-10min", c.cacheNames()[0]);
        assertTrue(c.key().contains("S3-F6"));
    }

    @Test
    void getBookingDetailsHasCacheableForS3F9With10Min() throws Exception {
        Cacheable c = annotationOf(BookingService.class, "getBookingDetails", Long.class);
        assertEquals("booking-10min", c.cacheNames()[0]);
        assertTrue(c.key().contains("S3-F9"));
    }

    @Test
    void getAnalyticsDashboardUsesConventionKeyAndNamedCache() throws Exception {
        Cacheable c = annotationOf(BookingService.class, "getAnalyticsDashboard",
                LocalDateTime.class, LocalDateTime.class);
        assertEquals("booking-10min", c.cacheNames()[0]);
        assertTrue(c.key().startsWith("'booking-service::S3-F10::"),
                "S3-F10 key must follow §4.4.5 convention (was 'S3-F10::' previously)");
    }

    @Test
    void listEndpointsAreNotCacheable() throws Exception {
        // §4.4.2: list endpoints must NOT be cached.
        assertNoCacheable(BookingService.class, "getAllBookings");
        assertNoCacheable(BookingItemService.class, "getAllBookingItems");
        // Spec §4.4.1 only enumerates F1/F3/F5/F6/F9 for S3 — getBookingItems
        // (sub-resource list) is neither in the feature list nor a CRUD GET-by-ID
        // and therefore must NOT be cached.
        assertNoCacheable(BookingService.class, "getBookingItems", Long.class);
    }

    // ---------- §4.4.4 invalidation behavior ----------

    @Test
    void createBookingInvalidatesFeatureCachesAndEventDashboard() {
        Booking saved = new Booking();
        saved.setId(101L);
        saved.setEventId(42L);
        saved.setStatus(BookingStatus.PENDING);
        when(bookingRepository.save(any(Booking.class))).thenReturn(saved);

        bookingService.createBooking(new Booking());

        verify(cacheUtils).evict("booking-service::booking::101");
        verify(cacheUtils).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("event-service::S2-F12::42");
    }

    @Test
    void updateBookingInvalidatesBothOldAndNewEventIds() {
        Booking existing = new Booking();
        existing.setId(7L);
        existing.setEventId(50L);
        existing.setStatus(BookingStatus.PENDING);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(existing));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking patch = new Booking();
        patch.setEventId(99L);
        bookingService.updateBooking(7L, patch);

        verify(cacheUtils).evict("booking-service::booking::7");
        verify(cacheUtils).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("event-service::S2-F12::99"); // new
        verify(cacheUtils).evict("event-service::S2-F12::50"); // old
    }

    @Test
    void deleteBookingInvalidatesDetailFeatureAndEventDashboard() {
        Booking existing = new Booking();
        existing.setId(99L);
        existing.setEventId(13L);
        when(bookingRepository.findById(99L)).thenReturn(Optional.of(existing));

        bookingService.deleteBooking(99L);

        verify(cacheUtils).evict("booking-service::booking::99");
        verify(cacheUtils).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("event-service::S2-F12::13");
    }

    @Test
    void confirmBookingInvalidatesAllRelevant() {
        Booking pending = new Booking();
        pending.setId(11L);
        pending.setStatus(BookingStatus.PENDING);
        when(bookingRepository.findById(11L)).thenReturn(Optional.of(pending));
        EventDTO event = new EventDTO();
        event.setStatus("UPCOMING");
        when(eventClient.getEvent(33L)).thenReturn(event);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingService.confirmBooking(11L, 33L);

        verify(cacheUtils).evict("booking-service::booking::11");
        verify(cacheUtils).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("event-service::S2-F12::33");
    }

    @Test
    void cancelBookingInvalidatesAllRelevant() {
        Booking pending = new Booking();
        pending.setId(8L);
        pending.setEventId(77L);
        pending.setStatus(BookingStatus.PENDING);
        when(bookingRepository.findById(8L)).thenReturn(Optional.of(pending));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        bookingService.cancelBooking(8L);

        verify(cacheUtils).evict("booking-service::booking::8");
        verify(cacheUtils).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("event-service::S2-F12::77");
    }

    @Test
    void completeBookingInvalidatesAllRelevant() {
        Booking checkedIn = new Booking();
        checkedIn.setId(55L);
        checkedIn.setEventId(88L);
        checkedIn.setStatus(BookingStatus.CHECKED_IN);
        checkedIn.setTotalAmount(250.0);
        when(sagaTriggerService.completeBooking(55L)).thenReturn(checkedIn);

        bookingService.completeBooking(55L);

        verify(cacheUtils).evict("booking-service::booking::55");
        verify(cacheUtils).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("event-service::S2-F12::88");
    }

    @Test
    void addItemsToBookingInvalidatesAllRelevant() {
        Booking pending = new Booking();
        pending.setId(21L);
        pending.setEventId(60L);
        pending.setStatus(BookingStatus.PENDING);
        pending.setBookingItems(new ArrayList<BookingItem>());
        when(bookingRepository.findById(21L)).thenReturn(Optional.of(pending));
        EventDTO event = new EventDTO();
        event.setStatus("UPCOMING");
        when(eventClient.getEvent(60L)).thenReturn(event);
        when(bookingItemRepository.findMaxEventOrder(21L)).thenReturn(0);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingItemRequest req = new BookingItemRequest();
        req.setSessionId(1L);
        req.setSessionTitle("Op");
        req.setQuantity(1);
        req.setUnitPrice(100.0);

        bookingService.addItemsToBooking(21L, List.of(req));

        verify(cacheUtils).evict("booking-service::booking::21");
        verify(cacheUtils).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("event-service::S2-F12::60");
    }

    @Test
    void bookingItemWritesInvalidateItemDetailAndFeatureCaches() {
        Booking parent = new Booking();
        parent.setId(11L);
        parent.setEventId(40L);
        BookingItem existingItem = new BookingItem();
        existingItem.setId(33L);
        existingItem.setBooking(parent);

        when(bookingItemRepository.findById(33L)).thenReturn(Optional.of(existingItem));
        when(bookingItemRepository.save(any(BookingItem.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingItem patch = new BookingItem();
        patch.setQuantity(5);
        bookingItemService.updateBookingItem(33L, patch);

        verify(cacheUtils).evict("booking-service::booking-item::33");
        verify(cacheUtils, atLeastOnce()).evictByPattern("booking-service::S3-F*::*");
        verify(cacheUtils).evict("booking-service::booking::11");
        verify(cacheUtils).evict("event-service::S2-F12::40");
    }

    @Test
    void bookingItemDeleteOfMissingItemDoesNotInvalidate() {
        when(bookingItemRepository.findById(99L)).thenReturn(Optional.empty());

        bookingItemService.deleteBookingItem(99L);

        verify(cacheUtils, never()).evict(any());
        verify(cacheUtils, never()).evictByPattern(any());
    }

    // ---------- helpers ----------

    private static Cacheable annotationOf(Class<?> clazz, String name, Class<?>... params) throws NoSuchMethodException {
        Method m = clazz.getMethod(name, params);
        Cacheable c = m.getAnnotation(Cacheable.class);
        assertNotNull(c, clazz.getSimpleName() + "." + name + " must be @Cacheable");
        return c;
    }

    private static void assertNoCacheable(Class<?> clazz, String name, Class<?>... params) throws NoSuchMethodException {
        Method m = clazz.getMethod(name, params);
        assertEquals(null, m.getAnnotation(Cacheable.class),
                clazz.getSimpleName() + "." + name + " must NOT be @Cacheable (list endpoint, §4.4.2)");
    }

    private static void assertCacheConfig(Cacheable c, String expectedCacheName, String expectedKey) {
        assertEquals(expectedCacheName, c.cacheNames()[0]);
        assertEquals(expectedKey, c.key());
    }
}
