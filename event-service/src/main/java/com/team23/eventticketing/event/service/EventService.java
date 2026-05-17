package com.team23.eventticketing.event.service;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.NumberRangeQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.UntypedRangeQuery;
import co.elastic.clients.json.JsonData;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.team23.eventticketing.contracts.events.BookingPlacedEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.adapter.ElasticsearchHitAdapter;
import com.team23.eventticketing.event.adapter.ObjectArrayDtoAdapter;
import com.team23.eventticketing.event.config.CacheUtils;
import com.team23.eventticketing.event.dto.*;
import com.team23.eventticketing.event.model.*;
import com.team23.eventticketing.event.observer.EntityObserver;
import com.team23.eventticketing.event.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.rest.webmvc.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class EventService {

    private static final Logger log = LoggerFactory.getLogger(EventService.class);

    private final ObjectArrayDtoAdapter objectArrayDtoAdapter;
    private final EventRepository eventRepository;
    private final EventSessionRepository eventSessionRepository;
    private final ProcessedMessageRepository processedMessageRepository;
    private final EventSearchRepository eventSearchRepository;
    private final com.team23.eventticketing.contracts.feign.BookingServiceClient bookingServiceClient;
    private final com.team23.eventticketing.contracts.feign.UserServiceClient userServiceClient;
    private final com.team23.eventticketing.contracts.feign.SalesServiceClient salesServiceClient;
    private final com.team23.eventticketing.contracts.feign.TicketServiceClient ticketServiceClient;
    private final CacheUtils cacheUtils;
    private final ObjectMapper objectMapper;
    private final ElasticsearchOperations elasticsearchOperations;
    private final ElasticsearchHitAdapter elasticsearchHitAdapter;
    private final com.team23.eventticketing.event.observer.MongoEventLogger mongoEventLogger;
    private final com.team23.eventticketing.event.messaging.publishers.EventEventPublisher eventEventPublisher;

    @PersistenceContext
    private EntityManager entityManager;

    private final List<EntityObserver> observers = new ArrayList<>();

    public EventService(
            ObjectArrayDtoAdapter objectArrayDtoAdapter,
            EventRepository eventRepository,
            EventSessionRepository eventSessionRepository,
            ProcessedMessageRepository processedMessageRepository,
            EventSearchRepository eventSearchRepository,
            com.team23.eventticketing.contracts.feign.BookingServiceClient bookingServiceClient,
            com.team23.eventticketing.contracts.feign.UserServiceClient userServiceClient,
            com.team23.eventticketing.contracts.feign.SalesServiceClient salesServiceClient,
            com.team23.eventticketing.contracts.feign.TicketServiceClient ticketServiceClient,
            CacheUtils cacheUtils,
            ObjectMapper objectMapper,
            ElasticsearchOperations elasticsearchOperations,
            ElasticsearchHitAdapter elasticsearchHitAdapter,
            com.team23.eventticketing.event.observer.MongoEventLogger mongoEventLogger,
            com.team23.eventticketing.event.messaging.publishers.EventEventPublisher eventEventPublisher) {
        this.objectArrayDtoAdapter = objectArrayDtoAdapter;
        this.eventRepository = eventRepository;
        this.eventSessionRepository = eventSessionRepository;
        this.processedMessageRepository = processedMessageRepository;
        this.eventSearchRepository = eventSearchRepository;
        this.bookingServiceClient = bookingServiceClient;
        this.userServiceClient = userServiceClient;
        this.salesServiceClient = salesServiceClient;
        this.ticketServiceClient = ticketServiceClient;
        this.cacheUtils = cacheUtils;
        this.objectMapper = objectMapper;
        this.elasticsearchOperations = elasticsearchOperations;
        this.elasticsearchHitAdapter = elasticsearchHitAdapter;
        this.mongoEventLogger = mongoEventLogger;
        this.eventEventPublisher = eventEventPublisher;
    }



    @jakarta.annotation.PostConstruct
    public void init() {
        this.registerObserver(mongoEventLogger);
    }

    public void registerObserver(EntityObserver observer) {
        if (!observers.contains(observer)) {
            observers.add(observer);
        }
    }

    public void unregisterObserver(EntityObserver observer) {
        observers.remove(observer);
    }

    private void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) {
            observer.onEvent(eventType, payload);
        }
    }


    // CACHE: Invalidates specific event and does the required Wildcard deletion
    private void invalidateEventCaches(Long eventId) {
        if (eventId != null) {
            cacheUtils.evict("event-service::event::" + eventId);
        }
        cacheUtils.evictByPattern("event-service::S2-*");
    }

    // CACHE: Helper to read objects from Redis
    private <T> T getFromCache(String key, TypeReference<T> typeRef) {
        String cached = (String) cacheUtils.get(key);
        if (cached != null) {
            try { return objectMapper.readValue(cached, typeRef); }
            catch (Exception e) { /* Ignore and fallback to DB */ }
        }
        return null;
    }

    // CACHE: Helper to read single classes from Redis
    private <T> T getFromCacheClass(String key, Class<T> clazz) {
        String cached = (String) cacheUtils.get(key);
        if (cached != null) {
            try { return objectMapper.readValue(cached, clazz); }
            catch (Exception e) { /* Ignore and fallback to DB */ }
        }
        return null;
    }

    // CACHE: Helper to save to Redis as JSON string
    private void putInCache(String key, Object value, long ttlSeconds) {
        try { cacheUtils.put(key, objectMapper.writeValueAsString(value), ttlSeconds); }
        catch (Exception e) { /* Ignore */ }
    }

    // REPLACED createEvent with auto-index
    public Event createEvent(Event event) {
        Event saved = eventRepository.save(event);
        // Auto-index after creation
        indexEvent(saved.getId(), "auto_crud_create");
        invalidateEventCaches(saved.getId());
        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", saved.getId());
        payload.put("name", saved.getName());
        payload.put("status", saved.getStatus());
        notifyObservers("EVENT_CREATED", payload);

        return saved;
    }

    public List<Event> getAllEvents() {
        return eventRepository.findAll();
    }

    public Optional<Event> getEventById(Long id) {
        String key = "event-service::event::" + id;
        Event cached = getFromCacheClass(key, Event.class);
        if (cached != null) return Optional.of(cached);

        Optional<Event> event = eventRepository.findById(id);
        event.ifPresent(e -> putInCache(key, e, 900));
        return event;
    }

    // REPLACED updateEvent with auto-index
    public Event updateEvent(Long id, Event eventDetails) {
        Event existing = eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));

        existing.setName(eventDetails.getName());
        existing.setVenue(eventDetails.getVenue());
        existing.setCategory(eventDetails.getCategory());
        existing.setStatus(eventDetails.getStatus());
        existing.setRating(eventDetails.getRating());
        existing.setTotalRatings(eventDetails.getTotalRatings());
        existing.setEventDate(eventDetails.getEventDate());
        existing.setDetails(eventDetails.getDetails());

        Event saved = eventRepository.save(existing);
        // Auto-index after update
        indexEvent(saved.getId(), "auto_crud_update");
        invalidateEventCaches(id);
        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", id);
        payload.put("name", saved.getName());
        notifyObservers("EVENT_UPDATED", payload);

        return saved;    }

    // REPLACED deleteEvent with index removal
    public void deleteEvent(Long id) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
        // Remove from Elasticsearch index first
        removeFromIndex(id);
        eventRepository.delete(event);
        invalidateEventCaches(id);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", id);
        payload.put("name", event.getName());
        notifyObservers("EVENT_DELETED", payload);
    }

    // ── [S2-F1] Search Events by Category and Date Range ─────────────────────
    public List<Event> searchEvents(EventCategory category, LocalDate startDate, LocalDate endDate) {
        String key = "event-service::S2-F1::" + category + "_" + startDate + "_" + endDate;
        List<Event> cached = getFromCache(key, new TypeReference<List<Event>>() {});
        if (cached != null) return cached; // CACHE HIT

        LocalDateTime start = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime end = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        List<Event> result = eventRepository.findAll().stream()
                .filter(event -> category == null || event.getCategory() == category)
                .filter(event -> start == null || !event.getEventDate().isBefore(start))
                .filter(event -> end == null || !event.getEventDate().isAfter(end))
                .sorted(Comparator.comparing(Event::getEventDate))
                .collect(Collectors.toList());

        putInCache(key, result, 300);
        return result;
    }

    @Transactional
    public Event updateEventDetails(Long id, Map<String, Object> detailsUpdate) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));

        Map<String, Object> mergedDetails = new HashMap<>();
        if (event.getDetails() != null) mergedDetails.putAll(event.getDetails());
        if (detailsUpdate != null) mergedDetails.putAll(detailsUpdate);

        event.setDetails(mergedDetails);
        Event saved = eventRepository.save(event);

        invalidateEventCaches(id);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", id);
        payload.put("updatedDetails", detailsUpdate);
        notifyObservers("EVENT_DETAILS_UPDATED", payload);

        return saved;    }

    // ── [S2-F3] Get Event Booking Revenue Summary ─────────────────────────────
    public EventRevenueDTO getEventRevenue(Long id, LocalDate startDate, LocalDate endDate) {

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date cannot be after end date");
        }

        String key = "event-service::S2-F3::" + id + "_" + startDate + "_" + endDate;
        EventRevenueDTO cached = getFromCacheClass(key, EventRevenueDTO.class);
        if (cached != null) return cached;

        // 1. Verify Event exists locally (Throws 404 if not found)
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + id));

        // 2. Call Booking Service via Feign (passing dates as strings)
        com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO bookingStats;
        try {
            bookingStats = bookingServiceClient.getEventRevenue(
                    id,
                    startDate.toString(),
                    endDate.toString()
            );
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking data not found for event " + id);
        } catch (FeignException e) {
            log.warn("booking-service unavailable for event {} revenue: {}", id, e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking service temporarily unavailable");
        }

        // 3. Handle Type Conversions Safely
        // Convert Long to Integer
        Integer totalBookings = bookingStats.getTotalBookings() != null
                ? bookingStats.getTotalBookings().intValue() : 0;

        // Convert BigDecimal to Double
        Double totalRevenue = bookingStats.getTotalRevenue() != null
                ? bookingStats.getTotalRevenue().doubleValue() : 0.0;
        Double avgBookingAmount = bookingStats.getAverageBookingAmount() != null
                ? bookingStats.getAverageBookingAmount().doubleValue() : 0.0;

        // 4. Merge using your Builder pattern
        EventRevenueDTO dtoResult = EventRevenueDTO.builder()
                .eventId(event.getId())
                .name(event.getName())
                .totalBookings(totalBookings)
                .totalRevenue(totalRevenue)
                .averageBookingAmount(avgBookingAmount)
                .build();

        // 5. Cache the merged result
        putInCache(key, dtoResult, 600);
        return dtoResult;
    }

    // ── [S2-F4] Update Event Status ───────────────────────────────────────────
    @Transactional
    public void updateEventStatus(Long id, String status) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        EventStatus newStatus;
        try { newStatus = EventStatus.valueOf(status.toUpperCase()); }
        catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status.");
        }

        String oldStatusStr = event.getStatus() != null ? event.getStatus().toString() : "UNKNOWN";
        String newStatusStr = newStatus.toString();

        // Feign Read: Check active bookings before cancelling
        if (newStatus == EventStatus.CANCELLED) {
            int activeBookingsCount;
            try {
                activeBookingsCount = bookingServiceClient.getEventActiveBookingCount(id);
            } catch (FeignException e) {
                log.warn("booking-service unavailable for event {} active-count: {}", id, e.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking service temporarily unavailable");
            }
            if (activeBookingsCount > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot cancel event with active bookings.");
            }
        }

        eventRepository.updateStatusOnly(id, newStatusStr);
        invalidateEventCaches(id);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", id);
        payload.put("oldStatus", oldStatusStr);
        payload.put("newStatus", newStatusStr);
        notifyObservers("EVENT_STATUS_UPDATED", payload);


        eventEventPublisher.publishStatusChanged(
                new com.team23.eventticketing.contracts.events.EventStatusChangedEvent(id, oldStatusStr, newStatusStr)
        );
    }

    // ── [S2-F5] Filter Events by Detail Attribute (JSONB) ────────────────────
    public List<Event> searchEventsByDetails(String key, String value, String status) {
        String cacheKey = "event-service::S2-F5::" + key + "_" + value + "_" + status;
        List<Event> cached = getFromCache(cacheKey, new TypeReference<List<Event>>() {});
        if (cached != null) return cached;

        if (key == null || key.trim().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (value == null || value.trim().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (status != null && !status.trim().isEmpty()) {
            try { EventStatus.valueOf(status.toUpperCase()); }
            catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST); }
        }

        String statusParam = (status == null || status.trim().isEmpty()) ? null : status.toUpperCase();
        List<Event> result = eventRepository.searchByDetailsKeyValueAndStatus(key, value, statusParam);

        putInCache(cacheKey, result, 300);
        return result;
    }

    // ── [S2-F6] Top Rated Events Report ──────────────────────────────────────
    public List<TopEventDTO> getTopRatedEvents(int limit) {
        int validLimit = limit < 1 ? 10 : limit;
        String key = "event-service::S2-F6::" + validLimit;

        List<TopEventDTO> cached = getFromCache(key, new TypeReference<List<TopEventDTO>>() {});
        if (cached != null) return cached;

        List<Object[]> results = eventRepository.findTopRatedEventsWithBookingCount(validLimit);
        List<TopEventDTO> result = results.stream()
                .map(objectArrayDtoAdapter::adaptTopEvent)
                .collect(Collectors.toList());

        putInCache(key, result, 600);
        return result;
    }

    // ── [S2-F7] Rate an Event After Attendance ────────────────────────────────
    @Transactional
    public void rateEvent(Long eventId, RateEventRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        // 1. Validate Rating Range (Must be 1-5)
        if (request.getRating() < 1 || request.getRating() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rating must be between 1 and 5");
        }

        com.team23.eventticketing.contracts.dto.BookingDTO booking;
        try {
            booking = bookingServiceClient.getBooking(request.getBookingId());
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        } catch (FeignException e) {
            log.warn("booking-service unavailable for booking {}: {}", request.getBookingId(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking service temporarily unavailable");
        }

        if (!eventId.equals(booking.getEventId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking does not belong to this event");
        }
        if (!"COMPLETED".equalsIgnoreCase(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot rate an incomplete booking");
        }

        int currentTotalRatings = event.getTotalRatings() != null ? event.getTotalRatings() : 0;
        double currentRating = event.getRating() != null ? event.getRating() : 0.0;

        int newTotalRatings = currentTotalRatings + 1;
        double newRating = ((currentRating * currentTotalRatings) + request.getRating()) / newTotalRatings;

        eventRepository.updateRating(eventId, newRating, newTotalRatings);
        invalidateEventCaches(eventId);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", eventId);
        payload.put("bookingId", request.getBookingId());
        payload.put("ratingGiven", request.getRating());
        payload.put("newAverageRating", newRating);
        notifyObservers("EVENT_RATED", payload);

        eventEventPublisher.publishEventRated(
                new com.team23.eventticketing.contracts.events.EventRatedEvent(
                        eventId,
                        request.getBookingId(),
                        (double) request.getRating(),
                        booking.getUserId()
                )
        );
    }

    // ── [S2-F8] Verify Event Session ──────────────────────────────────────────
    @Transactional
    public Event verifySession(Long eventId, Long sessionId, Long verifiedBy) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (!session.getEvent().getId().equals(eventId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Session does not belong to this event");
        }
        if (session.getStartTime().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot verify a session that has already started");
        }

        // Feign Read: Fetch user to verify ADMIN role
        com.team23.eventticketing.contracts.dto.UserDTO verifier;
        try {
            verifier = userServiceClient.getUser(verifiedBy);
        } catch (FeignException.NotFound e) {
            // Unknown user → treat as not-admin (403)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verifier not found");
        } catch (FeignException e) {
            log.warn("user-service unavailable for user {}: {}", verifiedBy, e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "User service temporarily unavailable");
        }

        if (!"ADMIN".equalsIgnoreCase(verifier.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admins can verify sessions");
        }

        Map<String, Object> metadata = session.getMetadata();
        if (metadata == null) metadata = new HashMap<>();
        metadata.put("verifiedAt", LocalDateTime.now().toString());
        metadata.put("verifiedBy", verifiedBy);

        String metadataJson;
        try {
            metadataJson = objectMapper.writeValueAsString(metadata);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize metadata", e);
        }

        entityManager.clear();
        eventSessionRepository.updateVerification(sessionId, true, metadataJson);

        invalidateEventCaches(eventId);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", eventId);
        payload.put("sessionId", sessionId);
        payload.put("verifiedByUserId", verifiedBy);
        notifyObservers("SESSION_VERIFIED", payload);

        return eventRepository.findById(eventId).orElseThrow();
    }

    // ── [S2-F9] Get Events with Unverified Sessions ───────────────────────────
    public List<EventSessionAlertDTO> getEventsWithUnverifiedSessions() {
        String key = "event-service::S2-F9::all";
        List<EventSessionAlertDTO> cached = getFromCache(key, new TypeReference<List<EventSessionAlertDTO>>() {});
        if (cached != null) return cached;

        List<Event> events = eventRepository.findEventsWithUnverifiedSessions();
        List<EventSessionAlertDTO> result = events.stream().map(event -> {
            List<EventSession> unverified = event.getEventSessions().stream()
                    .filter(s -> !Boolean.TRUE.equals(s.getVerified()))
                    .collect(Collectors.toList());

            return EventSessionAlertDTO.builder()
                    .eventId(event.getId())
                    .eventName(event.getName())
                    .eventStatus(event.getStatus().toString())
                    .unverifiedSessions(unverified)
                    .build();
        }).collect(Collectors.toList());

        putInCache(key, result, 600);
        return result;
    }

    // ── [S2-F12] Get Event Performance Dashboard ──────────────────────────────
    public EventDashboardDTO getEventDashboard(Long eventId) {
        // We check the cache FIRST
        String cacheKey = "event-service::S2-F12::" + eventId;
        EventDashboardDTO dashboard = getFromCacheClass(cacheKey, EventDashboardDTO.class);

        if (dashboard != null) {
            // Log DASHBOARD_VIEWED even on cache hit
            Map<String, Object> payload = new HashMap<>();
            payload.put("eventId", eventId);
            payload.put("dashboardData", dashboard);
            notifyObservers("DASHBOARD_VIEWED", payload);
            return dashboard;
        }

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        // Feign Read: Booking Stats
        // Passing a wide date range to get ALL-TIME revenue using the S2-F3 endpoint
        com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO bookingStats;
        try {
            bookingStats = bookingServiceClient.getEventRevenue(eventId, "1970-01-01", "2099-12-31");
        } catch (FeignException e) {
            log.warn("booking-service unavailable for dashboard event {}: {}", eventId, e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking service temporarily unavailable");
        }

        long totalBookings = bookingStats.getTotalBookings() != null ? bookingStats.getTotalBookings() : 0L;
        double totalRevenue = bookingStats.getTotalRevenue() != null ? bookingStats.getTotalRevenue().doubleValue() : 0.0;

        // Feign Read: Ticket Stats
        com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO ticketStats;
        try {
            ticketStats = ticketServiceClient.getEventTicketSummary(eventId);
        } catch (FeignException e) {
            log.warn("ticket-service unavailable for dashboard event {}: {}", eventId, e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Ticket service temporarily unavailable");
        }
        long totalTicketsSold = ticketStats.getTotalTicketsSold() != null ? ticketStats.getTotalTicketsSold() : 0L;
        long usedTickets = ticketStats.getUsedCount() != null ? ticketStats.getUsedCount() : 0L;

        // Calculate Attendance Rate
        double averageAttendanceRate = totalTicketsSold == 0 ? 0.0 : (double) usedTickets / totalTicketsSold;

        dashboard = EventDashboardDTO.builder()
                .eventId(event.getId())
                .name(event.getName())
                .totalBookings(totalBookings)
                .totalRevenue(totalRevenue)
                .totalTicketsSold(totalTicketsSold)
                .averageAttendanceRate(averageAttendanceRate)
                .averageRating(event.getRating() != null ? event.getRating() : 0.0)
                .build();

        putInCache(cacheKey, dashboard, 600);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", eventId);
        payload.put("dashboardData", dashboard);
        notifyObservers("DASHBOARD_VIEWED", payload);

        return dashboard;
    }

    // ── [S2] GET /api/events/{id}/sessions/avg-capacity (exposed for Feign) ─────
    public com.team23.eventticketing.contracts.dto.AvgCapacityDTO getAvgCapacity(Long eventId) {
        eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        Double avg = eventSessionRepository.findAvgCapacityByEventId(eventId);
        com.team23.eventticketing.contracts.dto.AvgCapacityDTO dto = new com.team23.eventticketing.contracts.dto.AvgCapacityDTO();
        dto.setAvgCapacity(avg != null ? avg : 0.0);
        return dto;
    }

    // ── [S2] GET /api/events/{id}/venue-coords (exposed for Feign) ───────────
    public com.team23.eventticketing.contracts.dto.VenueCoordsDTO getVenueCoords(Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        Map<String, Object> details = event.getDetails();
        Double lat = null, lon = null;
        if (details != null) {
            Object latObj = details.get("venueLat");
            Object lonObj = details.get("venueLon");
            if (latObj != null) lat = ((Number) latObj).doubleValue();
            if (lonObj != null) lon = ((Number) lonObj).doubleValue();
        }
        com.team23.eventticketing.contracts.dto.VenueCoordsDTO dto = new com.team23.eventticketing.contracts.dto.VenueCoordsDTO();
        dto.setVenueLat(lat);
        dto.setVenueLon(lon);
        return dto;
    }

    // ── [S2-F11] Index Event for Search (Explicit endpoint) ───────────────────
    @Transactional
    public void indexEvent(Long eventId, String source) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + eventId));

        // Extract description from details JSONB
        String description = "";
        if (event.getDetails() != null && event.getDetails().containsKey("description")) {
            Object descObj = event.getDetails().get("description");
            description = descObj != null ? descObj.toString() : "";
        }

        // Create or update Elasticsearch document
        EventSearchDocument searchDoc = new EventSearchDocument(
                event.getId(),
                event.getName(),
                event.getCategory() != null ? event.getCategory().toString() : null,
                event.getVenue(),
                description,
                event.getEventDate(),
                event.getRating(),
                event.getStatus() != null ? event.getStatus().toString() : null
        );

        eventSearchRepository.save(searchDoc);

        // Log to MongoDB via Observer
        Map<String, Object> indexedFields = new HashMap<>();
        indexedFields.put("name", event.getName());
        indexedFields.put("category", event.getCategory() != null ? event.getCategory().toString() : null);
        indexedFields.put("venue", event.getVenue());
        indexedFields.put("description", description);
        indexedFields.put("eventDate", event.getEventDate());
        indexedFields.put("rating", event.getRating());
        indexedFields.put("status", event.getStatus() != null ? event.getStatus().toString() : null);

        // Build the final details map
        Map<String, Object> details = new HashMap<>();
        details.put("eventId", eventId);
        details.put("indexedFields", indexedFields);
        details.put("source", source);

        // Notify observers for MongoDB logging
        notifyObservers("INDEXED", details);
    }

    // ── Remove event from Elasticsearch index ─────────────────────────────────
    @Transactional
    public void removeFromIndex(Long eventId) {
        // Delete by id using the built-in method (since document ID = eventId)
        eventSearchRepository.deleteById(eventId);

        // Log deletion to MongoDB
        Map<String, Object> details = new HashMap<>();
        details.put("eventId", eventId);
        details.put("source", "auto_crud_delete");

        notifyObservers("EVENT_DELETED", details);
    }

    // ── [S2-F10] Full-Text Event Search ──────────────────────────────────────
    public List<EventSearchDocument> searchEventsFullText(
            String queryText,
            String category,
            String venue,
            String status,
            LocalDate startDate,
            LocalDate endDate,
            Double minRating,
            Double maxRating) {

        String cacheKey = "event-service::S2-F10::" + queryText + "_" + category + "_" + venue
                + "_" + status + "_" + startDate + "_" + endDate + "_" + minRating + "_" + maxRating;
        List<EventSearchDocument> cached = getFromCache(cacheKey, new TypeReference<List<EventSearchDocument>>() {});
        if (cached != null) return cached;

        try {
            List<Query> mustQueries = new ArrayList<>();
            List<Query> filterQueries = new ArrayList<>();

            if (queryText != null && !queryText.trim().isEmpty()) {
                String q = queryText;
                mustQueries.add(Query.of(qb -> qb.multiMatch(mm -> mm
                        .query(q)
                        .fields(List.of("name", "description", "venue"))
                )));
            }

            if (category != null && !category.trim().isEmpty()) {
                String cat = category.toUpperCase();
                filterQueries.add(Query.of(q -> q.term(t -> t
                        .field("category")
                        .value(cat)
                )));
            }

            if (venue != null && !venue.trim().isEmpty()) {
                String v = venue;
                filterQueries.add(Query.of(q -> q.match(m -> m
                        .field("venue")
                        .query(v)
                )));
            }

            if (status != null && !status.trim().isEmpty()) {
                String st = status.toUpperCase();
                filterQueries.add(Query.of(q -> q.term(t -> t
                        .field("status")
                        .value(st)
                )));
            }

            if (startDate != null || endDate != null) {
                LocalDate sd = startDate;
                LocalDate ed = endDate;
                DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
                filterQueries.add(Query.of(q -> q.range(r -> {
                    UntypedRangeQuery.Builder b = new UntypedRangeQuery.Builder().field("eventDate");
                    if (sd != null) b.gte(JsonData.of(sd.atStartOfDay().format(dtf)));
                    if (ed != null) b.lte(JsonData.of(ed.atTime(23, 59, 59).format(dtf)));
                    return r.untyped(b.build());
                })));
            }

            if (minRating != null || maxRating != null) {
                Double min = minRating;
                Double max = maxRating;
                filterQueries.add(Query.of(q -> q.range(r -> {
                    NumberRangeQuery.Builder b = new NumberRangeQuery.Builder().field("rating");
                    if (min != null) b.gte(min);
                    if (max != null) b.lte(max);
                    return r.number(b.build());
                })));
            }

            BoolQuery boolQuery = new BoolQuery.Builder()
                    .must(mustQueries)
                    .filter(filterQueries)
                    .build();

            NativeQuery nativeQuery = NativeQuery.builder()
                    .withQuery(Query.of(q -> q.bool(boolQuery)))
                    .build();

            SearchHits<EventSearchDocument> hits = elasticsearchOperations.search(
                    nativeQuery, EventSearchDocument.class);

            List<EventSearchDocument> result = hits.getSearchHits().stream()
                    .map(elasticsearchHitAdapter::adapt)
                    .collect(Collectors.toList());

            putInCache(cacheKey, result, 300);
            return result;
        } catch (Exception e) {
            return List.of();
        }
    }


    @Transactional
    public void handleBookingPlaced(BookingPlacedEvent event) {
        // Create a unique ID for this specific action and booking
        String idempotencyKey = "PLACED_" + event.bookingId();
        if (isMessageProcessed(idempotencyKey)) return;

        Event targetEvent = eventRepository.findById(event.eventId())
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + event.eventId()));

        //  Business Logic: Increment active bookings
        Map<String, Object> details = targetEvent.getDetails();
        if (details == null) details = new HashMap<>();

        int activeBookings = (int) details.getOrDefault("activeBookings", 0);
        details.put("activeBookings", activeBookings + 1);
        targetEvent.setDetails(details);

        eventRepository.save(targetEvent);

        //  Mark as processed & invalidate cache
        markMessageAsProcessed(idempotencyKey);
        invalidateEventCaches(event.eventId());

        //  Domain Audit
        Map<String, Object> audit = new HashMap<>();
        audit.put("bookingId", event.bookingId());
        audit.put("eventId", event.eventId());
        notifyObservers("BOOKING_PLACED_SAGA_STEP", audit);
    }

    @Transactional
    public void handleBookingCompleted(BookingCompletedEvent event) {
        String idempotencyKey = "COMPLETED_" + event.bookingId();
        if (isMessageProcessed(idempotencyKey)) return;

        Event targetEvent = eventRepository.findById(event.eventId())
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + event.eventId()));

        // 1. Business Logic: Increment completed bookings and revenue
        Map<String, Object> details = targetEvent.getDetails();
        if (details == null) details = new HashMap<>();

        int completedBookings = (int) details.getOrDefault("completedBookings", 0);
        double currentRevenue = 0.0;
        if (details.get("revenue") != null) {
            currentRevenue = ((Number) details.get("revenue")).doubleValue();
        }

        details.put("completedBookings", completedBookings + 1);
        // Using event.totalAmount() from your BookingCompletedEvent record
        details.put("revenue", currentRevenue + event.totalAmount().doubleValue());

        targetEvent.setDetails(details);
        eventRepository.save(targetEvent);

        // 2. Mark as processed & invalidate cache
        markMessageAsProcessed(idempotencyKey);
        invalidateEventCaches(event.eventId());

        // 3. Domain Audit
        Map<String, Object> audit = new HashMap<>();
        audit.put("bookingId", event.bookingId());
        audit.put("eventId", event.eventId());
        audit.put("revenueAdded", event.totalAmount());
        notifyObservers("BOOKING_COMPLETED_SAGA_STEP", audit);
    }

    @Transactional
    public void handleBookingCancelled(BookingCancelledEvent event) {
        String idempotencyKey = "CANCELLED_" + event.bookingId();
        if (isMessageProcessed(idempotencyKey)) return;

        Event targetEvent = eventRepository.findById(event.eventId())
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + event.eventId()));

        // 1. Business Logic: Decrement active bookings
        Map<String, Object> details = targetEvent.getDetails();
        if (details == null) details = new HashMap<>();

        int activeBookings = (int) details.getOrDefault("activeBookings", 0);
        details.put("activeBookings", Math.max(0, activeBookings - 1)); // Prevent negative counts

        targetEvent.setDetails(details);
        eventRepository.save(targetEvent);

        // 2. Mark as processed & invalidate cache
        markMessageAsProcessed(idempotencyKey);
        invalidateEventCaches(event.eventId());

        // 3. Domain Audit
        Map<String, Object> audit = new HashMap<>();
        audit.put("bookingId", event.bookingId());
        audit.put("eventId", event.eventId());
        audit.put("reason", event.reason()); // Capturing the cancellation reason
        notifyObservers("BOOKING_CANCELLED_SAGA_STEP", audit);
    }

    // --- Idempotency Helper Methods ---

    private boolean isMessageProcessed(String messageId) {
        if (processedMessageRepository.existsById(messageId)) {
            return true;
        }
        return false;
    }

    private void markMessageAsProcessed(String messageId) {
        try {
            processedMessageRepository.saveAndFlush(new ProcessedMessage(messageId));
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException("Message already processed: " + messageId);        }
    }
}
