package com.team23.eventticketing.event.service;

import com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO;
import com.team23.eventticketing.contracts.events.EventRatedEvent;
import com.team23.eventticketing.contracts.events.EventStatusChangedEvent;
import com.team23.eventticketing.contracts.feign.*;
import com.team23.eventticketing.event.config.CacheUtils;
import com.team23.eventticketing.event.dto.EventDashboardDTO;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.dto.RateEventRequest;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventSearchDocument;
import com.team23.eventticketing.event.model.EventStatus;
import com.team23.eventticketing.event.messaging.publishers.EventEventPublisher;
import com.team23.eventticketing.event.observer.MongoEventLogger;
import com.team23.eventticketing.event.repository.*;
import org.junit.jupiter.api.Test;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventCategory;
import com.team23.eventticketing.event.model.EventStatus;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private EventSearchRepository eventSearchRepository;

    @Mock
    private EventSessionRepository eventSessionRepository;

    @Mock
    private BookingServiceClient bookingServiceClient;

    @Captor
    private ArgumentCaptor<EventSearchDocument> esDocumentCaptor;

    @Captor
    private ArgumentCaptor<Object> observerPayloadCaptor;

    @Mock
    private MongoEventLogger mongoEventLogger;

    @Mock
    private TicketServiceClient ticketServiceClient;

    @Mock
    private UserServiceClient userServiceClient;

    @Mock
    private EventEventPublisher eventEventPublisher;

    @Mock
    private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        // This forces Mockito to inject the EntityManager mock into the field,
        // bypassing the constructor!
        ReflectionTestUtils.setField(eventService, "entityManager", entityManager);
    }

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private CacheUtils cacheUtils;

    @InjectMocks
    private EventService eventService;

    // =========================================================================
    // [S2-F3] Get Event Booking Revenue Summary Tests
    // =========================================================================

    @Test
    void getEventRevenue_ShouldMergeLocalEventWithRemoteFeignData() {
        // --- SETUP ---
        Long eventId = 1L;
        LocalDate startDate = LocalDate.of(2026, 3, 1);
        LocalDate endDate = LocalDate.of(2026, 3, 31);

        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("Cairo Jazz Festival");

        EventBookingRevenueDTO mockFeignResponse = new EventBookingRevenueDTO();
        mockFeignResponse.setTotalBookings(5L);
        mockFeignResponse.setTotalRevenue(new BigDecimal("3500.00"));
        mockFeignResponse.setAverageBookingAmount(new BigDecimal("700.00"));

        when(cacheUtils.get(anyString())).thenReturn(null);
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventRevenue(eventId, startDate.toString(), endDate.toString()))
                .thenReturn(mockFeignResponse);

        // --- ACTION ---
        EventRevenueDTO result = eventService.getEventRevenue(eventId, startDate, endDate);

        // --- VERIFY ---
        assertEquals(eventId, result.getEventId());
        assertEquals("Cairo Jazz Festival", result.getName());
        assertEquals(5, result.getTotalBookings());
        assertEquals(3500.0, result.getTotalRevenue());
        assertEquals(700.0, result.getAverageBookingAmount());
    }

    // =========================================================================
    // [S2-F4] Update Event Status Tests
    // =========================================================================

    @Test
    void updateEventStatus_ShouldCancelAndPublish_WhenNoActiveBookings() {
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setStatus(EventStatus.UPCOMING);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventActiveBookingCount(eventId)).thenReturn(0);

        // --- ACTION ---
        eventService.updateEventStatus(eventId, "CANCELLED");

        // --- VERIFY ---
        verify(eventRepository, times(1)).updateStatusOnly(eventId, "CANCELLED");
        verify(cacheUtils, times(1)).evict("event-service::event::" + eventId);

        ArgumentCaptor<EventStatusChangedEvent> eventCaptor = ArgumentCaptor.forClass(EventStatusChangedEvent.class);
        verify(eventEventPublisher, times(1)).publishStatusChanged(eventCaptor.capture());

        EventStatusChangedEvent publishedMessage = eventCaptor.getValue();
        assertEquals(eventId, publishedMessage.eventId());
        assertEquals("UPCOMING", publishedMessage.oldStatus());
        assertEquals("CANCELLED", publishedMessage.newStatus());
    }

    @Test
    void updateEventStatus_ShouldThrow400_WhenActiveBookingsExist() {
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setStatus(EventStatus.UPCOMING);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventActiveBookingCount(eventId)).thenReturn(1);

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.updateEventStatus(eventId, "CANCELLED");
        });

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(eventRepository, never()).updateStatusOnly(any(), any());
        verify(eventEventPublisher, never()).publishStatusChanged(any());
    }

    // =========================================================================
    // [S2-F7] Rate an Event After Attendance Tests
    // =========================================================================

    @Test
    void rateEvent_ShouldCalculateNewRatingAndPublish_WhenValid() {
        // --- SETUP ---
        Long eventId = 1L;
        Long bookingId = 10L;
        Long userId = 55L;

        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setRating(0.0);
        mockEvent.setTotalRatings(0);

        RateEventRequest request = new RateEventRequest();
        request.setBookingId(bookingId);
        // Using int or double here depends on your RateEventRequest definition.
        // We will pass an integer 5 assuming Java will autobox or cast it.
        request.setRating(5);

        com.team23.eventticketing.contracts.dto.BookingDTO mockBooking = new com.team23.eventticketing.contracts.dto.BookingDTO();
        mockBooking.setId(bookingId);
        mockBooking.setEventId(eventId);
        mockBooking.setUserId(userId);
        mockBooking.setStatus("COMPLETED");

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getBooking(bookingId)).thenReturn(mockBooking);

        // --- ACTION ---
        eventService.rateEvent(eventId, request);

        // --- VERIFY ---
        verify(eventRepository, times(1)).updateRating(eventId, 5.0, 1);

        ArgumentCaptor<EventRatedEvent> eventCaptor = ArgumentCaptor.forClass(EventRatedEvent.class);
        verify(eventEventPublisher, times(1)).publishEventRated(eventCaptor.capture());

        EventRatedEvent publishedMessage = eventCaptor.getValue();
        assertEquals(eventId, publishedMessage.eventId());
        assertEquals(bookingId, publishedMessage.bookingId());
        assertEquals(5.0, publishedMessage.rating());
        assertEquals(userId, publishedMessage.userId());
    }

    @Test
    void rateEvent_ShouldThrow400_WhenRatingIsOutOfRange() {
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        RateEventRequest request = new RateEventRequest();
        request.setBookingId(10L);
        request.setRating(6); // Invalid rating!

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.rateEvent(eventId, request);
        });

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(bookingServiceClient, never()).getBooking(any());
    }

    @Test
    void rateEvent_ShouldThrow400_WhenBookingIsNotCompleted() {
        // --- SETUP ---
        Long eventId = 1L;
        Long bookingId = 10L;

        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        RateEventRequest request = new RateEventRequest();
        request.setBookingId(bookingId);
        request.setRating(4);

        com.team23.eventticketing.contracts.dto.BookingDTO mockBooking = new com.team23.eventticketing.contracts.dto.BookingDTO();
        mockBooking.setEventId(eventId);
        mockBooking.setStatus("PENDING"); // Invalid status!

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getBooking(bookingId)).thenReturn(mockBooking);

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.rateEvent(eventId, request);
        });

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(eventRepository, never()).updateRating(anyLong(), anyDouble(), anyInt());
    }

    // =========================================================================
    // [S2-F8] Verify Event Session Tests
    // =========================================================================

    @Test
    void verifySession_ShouldVerify_WhenUserIsAdmin() {
        // --- SETUP ---
        Long eventId = 1L;
        Long sessionId = 10L;
        Long adminUserId = 3L;

        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        com.team23.eventticketing.event.model.EventSession mockSession = new com.team23.eventticketing.event.model.EventSession();
        mockSession.setId(sessionId);
        mockSession.setEvent(mockEvent);
        mockSession.setStartTime(java.time.LocalDateTime.now().plusDays(1)); // Future start time

        com.team23.eventticketing.contracts.dto.UserDTO mockAdminUser = new com.team23.eventticketing.contracts.dto.UserDTO();
        mockAdminUser.setId(adminUserId);
        mockAdminUser.setRole("ADMIN");

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(eventSessionRepository.findById(sessionId)).thenReturn(Optional.of(mockSession));
        when(userServiceClient.getUser(adminUserId)).thenReturn(mockAdminUser);

        // --- ACTION ---
        eventService.verifySession(eventId, sessionId, adminUserId);

        // --- VERIFY ---
        verify(eventSessionRepository, times(1)).updateVerification(eq(sessionId), eq(true), anyString());
        verify(cacheUtils, times(1)).evict("event-service::event::" + eventId);
    }

    @Test
    void verifySession_ShouldThrow403_WhenUserIsAttendee() {
        // --- SETUP ---
        Long eventId = 1L;
        Long sessionId = 10L;
        Long attendeeUserId = 2L;

        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        com.team23.eventticketing.event.model.EventSession mockSession = new com.team23.eventticketing.event.model.EventSession();
        mockSession.setId(sessionId);
        mockSession.setEvent(mockEvent);
        mockSession.setStartTime(java.time.LocalDateTime.now().plusDays(1));

        com.team23.eventticketing.contracts.dto.UserDTO mockAttendeeUser = new com.team23.eventticketing.contracts.dto.UserDTO();
        mockAttendeeUser.setId(attendeeUserId);
        mockAttendeeUser.setRole("ATTENDEE");

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(eventSessionRepository.findById(sessionId)).thenReturn(Optional.of(mockSession));
        when(userServiceClient.getUser(attendeeUserId)).thenReturn(mockAttendeeUser);

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.verifySession(eventId, sessionId, attendeeUserId);
        });

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(eventSessionRepository, never()).updateVerification(anyLong(), anyBoolean(), anyString());
    }

    @Test
    void verifySession_ShouldThrow403_WhenUserIsNotFound() {
        // --- SETUP ---
        Long eventId = 1L;
        Long sessionId = 10L;
        Long unknownUserId = 999L;

        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        com.team23.eventticketing.event.model.EventSession mockSession = new com.team23.eventticketing.event.model.EventSession();
        mockSession.setId(sessionId);
        mockSession.setEvent(mockEvent);
        mockSession.setStartTime(java.time.LocalDateTime.now().plusDays(1));

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(eventSessionRepository.findById(sessionId)).thenReturn(Optional.of(mockSession));

        // Simulate Feign throwing an exception (e.g., 404 from User Service)
        when(userServiceClient.getUser(unknownUserId)).thenThrow(new RuntimeException("User not found"));

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.verifySession(eventId, sessionId, unknownUserId);
        });

        // The try/catch in the service should swallow the 404 and spit out a 403
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(eventSessionRepository, never()).updateVerification(anyLong(), anyBoolean(), anyString());
    }

    // =========================================================================
    // [S2-F12] Get Event Performance Dashboard Tests
    // =========================================================================

    @Test
    void getEventDashboard_ShouldAggregateFeignData_WhenEventExists() {
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("Tech Conference 2026");
        mockEvent.setRating(4.5);

        // Mock Booking Service Response
        EventBookingRevenueDTO mockBookingStats = new EventBookingRevenueDTO();
        mockBookingStats.setTotalBookings(4L);
        mockBookingStats.setTotalRevenue(new BigDecimal("1400.00"));

        // Mock Ticket Service Response
        com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO mockTicketStats =
                new com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO();
        mockTicketStats.setTotalTicketsSold(10L);
        mockTicketStats.setUsedCount(7L);

        when(cacheUtils.get(anyString())).thenReturn(null);
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventRevenue(eq(eventId), anyString(), anyString())).thenReturn(mockBookingStats);
        when(ticketServiceClient.getEventTicketSummary(eventId)).thenReturn(mockTicketStats);

        // --- ACTION ---
        EventDashboardDTO dashboard = eventService.getEventDashboard(eventId);

        // --- VERIFY ---
        assertEquals(eventId, dashboard.getEventId());
        assertEquals("Tech Conference 2026", dashboard.getName());
        assertEquals(4L, dashboard.getTotalBookings());
        assertEquals(1400.0, dashboard.getTotalRevenue());
        assertEquals(10L, dashboard.getTotalTicketsSold());
        assertEquals(0.7, dashboard.getAverageAttendanceRate(), 0.001); // 7 / 10
        assertEquals(4.5, dashboard.getAverageRating());
    }

    @Test
    void getEventDashboard_ShouldReturnZeros_WhenNoBookingsOrTickets() {
        // --- SETUP ---
        Long eventId = 2L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("Empty Event");
        mockEvent.setRating(4.5); // Rating is local

        // Empty Responses
        EventBookingRevenueDTO emptyBookingStats = new EventBookingRevenueDTO(); // Null values by default
        com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO emptyTicketStats =
                new com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO(); // Null values by default

        when(cacheUtils.get(anyString())).thenReturn(null);
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventRevenue(eq(eventId), anyString(), anyString())).thenReturn(emptyBookingStats);
        when(ticketServiceClient.getEventTicketSummary(eventId)).thenReturn(emptyTicketStats);

        // --- ACTION ---
        EventDashboardDTO dashboard = eventService.getEventDashboard(eventId);

        // --- VERIFY ---
        assertEquals(0L, dashboard.getTotalBookings());
        assertEquals(0.0, dashboard.getTotalRevenue());
        assertEquals(0L, dashboard.getTotalTicketsSold());
        assertEquals(0.0, dashboard.getAverageAttendanceRate()); // Handled division by zero!
        assertEquals(4.5, dashboard.getAverageRating());
    }

    @Test
    void getEventDashboard_ShouldThrow404_WhenEventNotFound() {
        Long invalidEventId = 999L;

        when(cacheUtils.get(anyString())).thenReturn(null);
        when(eventRepository.findById(invalidEventId)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.getEventDashboard(invalidEventId);
        });

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        // Verify Feign clients were NEVER called to save network traffic
        verify(bookingServiceClient, never()).getEventRevenue(anyLong(), anyString(), anyString());
        verify(ticketServiceClient, never()).getEventTicketSummary(anyLong());
    }

    // =========================================================================
    // [S2] GET /api/events/{id}/sessions/avg-capacity Tests
    // =========================================================================

    @Test
    void getAvgCapacity_ShouldReturnAverage_WhenSessionsExist() {
        Long eventId = 5L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(eventSessionRepository.findAvgCapacityByEventId(eventId)).thenReturn(500.0);

        com.team23.eventticketing.contracts.dto.AvgCapacityDTO result =
                eventService.getAvgCapacity(eventId);

        assertEquals(500.0, result.getAvgCapacity());
    }

    @Test
    void getAvgCapacity_ShouldReturnZero_WhenNoSessions() {
        Long eventId = 6L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(eventSessionRepository.findAvgCapacityByEventId(eventId)).thenReturn(0.0);

        com.team23.eventticketing.contracts.dto.AvgCapacityDTO result =
                eventService.getAvgCapacity(eventId);

        assertEquals(0.0, result.getAvgCapacity());
    }

    @Test
    void getAvgCapacity_ShouldThrow404_WhenEventNotFound() {
        Long invalidEventId = 999L;
        when(eventRepository.findById(invalidEventId)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.getAvgCapacity(invalidEventId);
        });

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(eventSessionRepository, never()).findAvgCapacityByEventId(anyLong());
    }

    // =========================================================================
    // [S2] GET /api/events/{id}/venue-coords Tests
    // =========================================================================

    @Test
    void getVenueCoords_ShouldReturnLatLon_FromDetailsJsonb() {
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        java.util.Map<String, Object> details = new java.util.HashMap<>();
        details.put("venueLat", 30.04);
        details.put("venueLon", 31.23);
        mockEvent.setDetails(details);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        com.team23.eventticketing.contracts.dto.VenueCoordsDTO result =
                eventService.getVenueCoords(eventId);

        assertEquals(30.04, result.getVenueLat());
        assertEquals(31.23, result.getVenueLon());
    }

    @Test
    void getVenueCoords_ShouldReturnNulls_WhenDetailsMissingCoords() {
        Long eventId = 2L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setDetails(new java.util.HashMap<>());

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        com.team23.eventticketing.contracts.dto.VenueCoordsDTO result =
                eventService.getVenueCoords(eventId);

        assertEquals(null, result.getVenueLat());
        assertEquals(null, result.getVenueLon());
    }

    @Test
    void getVenueCoords_ShouldThrow404_WhenEventNotFound() {
        Long invalidEventId = 999L;
        when(eventRepository.findById(invalidEventId)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.getVenueCoords(invalidEventId);
        });

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void getEventDashboard_ShouldNotifyMongoObserver() {
        eventService.registerObserver(mongoEventLogger);
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("Tech Conference");

        // Mock the required Feign clients & Repos to let the method run
        when(cacheUtils.get(anyString())).thenReturn(null);
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        // Provide empty stats so the method completes successfully
        when(bookingServiceClient.getEventRevenue(eq(eventId), anyString(), anyString()))
                .thenReturn(new com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO());
        when(ticketServiceClient.getEventTicketSummary(eventId))
                .thenReturn(new com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO());

        // --- ACTION ---
        eventService.getEventDashboard(eventId);

        // --- VERIFY ---
        // We use ArgumentCaptor to capture the Map payload passed to the observer
        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);

        verify(mongoEventLogger, times(1)).onEvent(eq("DASHBOARD_VIEWED"), payloadCaptor.capture());

        Map<String, Object> capturedPayload = (Map<String, Object>) payloadCaptor.getValue();
        assertEquals(eventId, capturedPayload.get("eventId"));
        assertNotNull(capturedPayload.get("dashboardData"));
    }

    @Test
    void indexEvent_WithAllFieldsPopulated_ShouldMapAndLogPerfectly() {
        // --- 1. SETUP: Register the Mock Observer ---
        eventService.registerObserver(mongoEventLogger);

        // --- 2. SETUP: Create a fully populated Event ---
        Long eventId = 999L;
        Event fullyPopulatedEvent = new Event();
        fullyPopulatedEvent.setId(eventId);
        fullyPopulatedEvent.setName("Global Tech Summit 2026");

        // Assuming your EventCategory enum has something like CONFERENCE or WORKSHOP.
        // Adjust this to match whatever your actual enum values are!
        fullyPopulatedEvent.setCategory(EventCategory.CONFERENCE);
        fullyPopulatedEvent.setVenue("Cairo International Convention Centre");
        fullyPopulatedEvent.setStatus(EventStatus.UPCOMING);
        fullyPopulatedEvent.setEventDate(LocalDateTime.of(2026, 8, 15, 9, 0));
        fullyPopulatedEvent.setRating(4.8);

        // Add the JSONB details map
        Map<String, Object> details = new HashMap<>();
        details.put("description", "A massive tech conference covering AI and Microservices.");
        details.put("expectedAttendance", 5000); // Extra field just to ensure it doesn't break
        fullyPopulatedEvent.setDetails(details);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(fullyPopulatedEvent));

        // --- 3. ACTION ---
        String testSource = "manual_admin_trigger";
        eventService.indexEvent(eventId, testSource);

        // --- 4. VERIFY: Elasticsearch Mapping ---
        verify(eventSearchRepository, times(1)).save(esDocumentCaptor.capture());
        EventSearchDocument savedDoc = esDocumentCaptor.getValue();

        // Assert every single field mapped correctly to the ES Document
        assertEquals(eventId, savedDoc.getId());
        assertEquals("Global Tech Summit 2026", savedDoc.getName());
        assertEquals("CONFERENCE", savedDoc.getCategory());
        assertEquals("Cairo International Convention Centre", savedDoc.getVenue());
        assertEquals("A massive tech conference covering AI and Microservices.", savedDoc.getDescription());
        assertEquals(LocalDateTime.of(2026, 8, 15, 9, 0), savedDoc.getEventDate());
        assertEquals(4.8, savedDoc.getRating());
        assertEquals("UPCOMING", savedDoc.getStatus());

        // --- 5. VERIFY: MongoDB Audit Log ---
        verify(mongoEventLogger, times(1)).onEvent(eq("INDEXED"), observerPayloadCaptor.capture());
        Map<String, Object> auditPayload = (Map<String, Object>) observerPayloadCaptor.getValue();

        assertEquals(eventId, auditPayload.get("eventId"));
        assertEquals(testSource, auditPayload.get("source"));

        // Verify the inner "indexedFields" map
        assertNotNull(auditPayload.get("indexedFields"));
        Map<String, Object> indexedFields = (Map<String, Object>) auditPayload.get("indexedFields");

        assertEquals("Global Tech Summit 2026", indexedFields.get("name"));
        assertEquals("CONFERENCE", indexedFields.get("category"));
        assertEquals("Cairo International Convention Centre", indexedFields.get("venue"));
        assertEquals("A massive tech conference covering AI and Microservices.", indexedFields.get("description"));
        assertEquals(4.8, indexedFields.get("rating"));
        assertEquals("UPCOMING", indexedFields.get("status"));
    }

    @Test
    void testTC44_indexEvent_ShouldSaveToElasticsearchRepository() {
        // --- SETUP ---
        Long eventId = 845039220L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("TC44Entity_845039220"); // The exact name TC44 looks for
        mockEvent.setCategory(EventCategory.CONCERT); // Assuming you have an enum here
        mockEvent.setVenue("Madison Square Garden");

        // FIX: Changed from PUBLISHED to UPCOMING to match your EventStatus enum
        mockEvent.setStatus(EventStatus.UPCOMING);
        mockEvent.setEventDate(LocalDateTime.now().plusDays(10));

        Map<String, Object> details = new HashMap<>();
        details.put("description", "Broadway musical with live orchestra");
        mockEvent.setDetails(details);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        // --- ACTION ---
        eventService.indexEvent(eventId, "auto_crud_create");

        // --- VERIFY ---
        // FIX: Ensuring eventSearchRepository is called correctly
        verify(eventSearchRepository, times(1)).save(esDocumentCaptor.capture());

        EventSearchDocument savedDoc = esDocumentCaptor.getValue();

        assertEquals(eventId, savedDoc.getId());
        assertEquals("TC44Entity_845039220", savedDoc.getName());
        assertEquals("CONCERT", savedDoc.getCategory());
        assertEquals("Madison Square Garden", savedDoc.getVenue());
        assertEquals("Broadway musical with live orchestra", savedDoc.getDescription());

        // FIX: Check for UPCOMING instead of PUBLISHED
        assertEquals("UPCOMING", savedDoc.getStatus());
    }

    @Test
    void testTC43_indexEvent_ShouldNotifyObserverWithExplicitSource() {
        // --- SETUP ---
        // Manually register the mock observer because Mockito ignores @PostConstruct
        eventService.registerObserver(mongoEventLogger);

        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("Explicit Indexing Event");
        mockEvent.setDetails(new HashMap<>());

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        // --- ACTION ---
        // Simulating the controller call: POST /api/events/{id}/index
        eventService.indexEvent(eventId, "explicit");

        // --- VERIFY ---
        // 1. Verify the observer was called with the exact "INDEXED" action string
        verify(mongoEventLogger, times(1)).onEvent(eq("INDEXED"), observerPayloadCaptor.capture());

        // 2. Assert the payload contains the correct source
        Map<String, Object> payload = (Map<String, Object>) observerPayloadCaptor.getValue();

        assertEquals(eventId, payload.get("eventId"));
        assertEquals("explicit", payload.get("source"), "The source must be 'explicit' for TC43 to pass");

        // Ensure the indexed fields were attached to the audit log
        assertNotNull(payload.get("indexedFields"));
        Map<String, Object> indexedFields = (Map<String, Object>) payload.get("indexedFields");
        assertEquals("Explicit Indexing Event", indexedFields.get("name"));
    }
}