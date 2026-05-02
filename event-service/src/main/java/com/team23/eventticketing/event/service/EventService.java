package com.team23.eventticketing.event.service;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.NumberRangeQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.UntypedRangeQuery;
import co.elastic.clients.json.JsonData;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.adapter.ElasticsearchHitAdapter;
import com.team23.eventticketing.event.adapter.ObjectArrayDtoAdapter;
import com.team23.eventticketing.event.config.CacheUtils;
import com.team23.eventticketing.event.dto.*;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventSearchDocument;
import com.team23.eventticketing.event.model.EventCategory;
import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.model.EventStatus;
import com.team23.eventticketing.event.model.UserRef;
import com.team23.eventticketing.event.model.EventSearchDocument;
import com.team23.eventticketing.event.observer.EntityObserver;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.repository.EventSessionRepository;
import com.team23.eventticketing.event.repository.UserRefRepository;
import com.team23.eventticketing.event.repository.EventSearchRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class EventService {

    private static final Logger logger = LoggerFactory.getLogger(EventService.class);

    @Autowired
    private ObjectArrayDtoAdapter objectArrayDtoAdapter;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private EventSessionRepository eventSessionRepository;

    @Autowired
    private UserRefRepository userRefRepository;

    @Autowired
    private EventSearchRepository eventSearchRepository;

    // CACHE: Inject CacheUtils and Spring's pre-configured ObjectMapper (handles Dates safely)
    @Autowired
    private CacheUtils cacheUtils;

    @Autowired
    private ObjectMapper objectMapper;

    private final List<EntityObserver> observers = new ArrayList<>();

    @Autowired
    private com.team23.eventticketing.event.observer.MongoEventLogger mongoEventLogger;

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

    @Autowired
    private ElasticsearchOperations elasticsearchOperations;

    @Autowired
    private ElasticsearchHitAdapter elasticsearchHitAdapter;

    @PersistenceContext
    private EntityManager entityManager;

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
        String key = "event-service::S2-F3::" + id + "_" + startDate + "_" + endDate;
        EventRevenueDTO cached = getFromCacheClass(key, EventRevenueDTO.class);
        if (cached != null) return cached;

        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + id));

        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);

        Object[] result = eventRepository.getRevenueSummary(id, start, end);
        EventRevenueDTO dtoResult = objectArrayDtoAdapter.adaptRevenue(result, event);

        putInCache(key, dtoResult, 600);
        return dtoResult;
    }

    // ── [S2-F4] Update Event Status ───────────────────────────────────────────
    @Transactional
    public void updateEventStatus(Long id, String status) {
        eventRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        EventStatus newStatus;
        try { newStatus = EventStatus.valueOf(status.toUpperCase()); }
        catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status.");
        }

        if (newStatus == EventStatus.CANCELLED) {
            long activeBookingsCount = eventRepository.countActiveBookingsByEventId(id);
            if (activeBookingsCount > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot cancel event");
            }
        }

        eventRepository.updateStatusOnly(id, newStatus.toString());
        invalidateEventCaches(id);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", id);
        payload.put("newStatus", newStatus.toString());
        notifyObservers("EVENT_STATUS_UPDATED", payload);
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

        if (request.getRating() < 1 || request.getRating() > 5) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);

        BookingRef booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (!eventId.equals(booking.getEventId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (!"COMPLETED".equals(booking.getStatus())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);

        int newTotalRatings = event.getTotalRatings() + 1;
        double newRating = ((event.getRating() * event.getTotalRatings()) + request.getRating()) / newTotalRatings;

        eventRepository.updateRating(eventId, newRating, newTotalRatings);
        invalidateEventCaches(eventId);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", eventId);
        payload.put("bookingId", request.getBookingId());
        payload.put("ratingGiven", request.getRating());
        payload.put("newAverageRating", newRating);
        notifyObservers("EVENT_RATED", payload);
    }

    // ── [S2-F8] Verify Event Session ──────────────────────────────────────────
    @Transactional
    public Event verifySession(Long eventId, Long sessionId, Long verifiedBy) {
        eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));

        if (!session.getEvent().getId().equals(eventId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (session.getStartTime().isBefore(LocalDateTime.now())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);

        UserRef verifier = userRefRepository.findById(verifiedBy)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Verifier not found"));

        if (!"ADMIN".equals(verifier.getRole())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);

        Map<String, Object> metadata = session.getMetadata();
        if (metadata == null) metadata = new HashMap<>();
        metadata.put("verifiedAt", LocalDateTime.now().toString());
        metadata.put("verifiedBy", verifiedBy);

        String metadataJson;
        try { metadataJson = objectMapper.writeValueAsString(metadata); }
        catch (Exception e) { throw new RuntimeException("Failed to serialize metadata", e); }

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

    // [S2-F12] Get Event Performance Dashboard ─────────────────────────────
    public EventDashboardDTO getEventDashboard(Long eventId) {

        // We check the cache FIRST
        String cacheKey = "event-service::S2-F12::" + eventId;
        EventDashboardDTO dashboard = getFromCacheClass(cacheKey, EventDashboardDTO.class);

        // If it is NOT in the cache
        if (dashboard == null) {

            Event event = eventRepository.findById(eventId)
                    .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + eventId));

            List<Object[]> bookingResults = eventRepository.getDashboardBookingStats(eventId);
            Object[] bookingStats = bookingResults.isEmpty() ? new Object[]{0, 0.0} : bookingResults.get(0);
            Long totalBookings = ((Number) bookingStats[0]).longValue();
            Double totalRevenue = ((Number) bookingStats[1]).doubleValue();

            List<Object[]> ticketResults = eventRepository.getDashboardTicketStats(eventId);
            Object[] ticketStats = ticketResults.isEmpty() ? new Object[]{0, 0} : ticketResults.get(0);
            Long totalTicketsSold = ((Number) ticketStats[0]).longValue();
            Long usedTickets = ((Number) ticketStats[1]).longValue();

            Double averageAttendanceRate = totalTicketsSold == 0 ? 0.0 : (double) usedTickets / totalTicketsSold;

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
        }

        // Log DASHBOARD_VIEWED independently of cache hit!
        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", eventId);
        payload.put("dashboardData", dashboard);

        notifyObservers("DASHBOARD_VIEWED", payload);

        return dashboard;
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
        logger.info("Indexed event {} in Elasticsearch from source: {}", eventId, source);

        // Log to MongoDB via Observer
        Map<String, Object> details = new HashMap<>();
        details.put("eventId", eventId);
        details.put("indexedFields", Map.of(
                "name", event.getName(),
                "category", event.getCategory() != null ? event.getCategory().toString() : null,
                "venue", event.getVenue(),
                "description", description,
                "eventDate", event.getEventDate(),
                "rating", event.getRating(),
                "status", event.getStatus() != null ? event.getStatus().toString() : null
        ));
        details.put("source", source);

        // Notify observers for MongoDB logging
        if (observers != null) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("eventId", eventId);
            payload.put("details", details);
            for (EntityObserver observer : observers) {
                observer.onEvent("INDEXED", payload);
            }
        }
    }

    // ── Remove event from Elasticsearch index ─────────────────────────────────
    @Transactional
    public void removeFromIndex(Long eventId) {
        // Delete by id using the built-in method (since document ID = eventId)
        eventSearchRepository.deleteById(eventId);
        logger.info("Removed event {} from Elasticsearch index", eventId);

        // Log deletion to MongoDB
        Map<String, Object> details = new HashMap<>();
        details.put("eventId", eventId);
        details.put("source", "auto_crud_delete");

        if (observers != null) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("eventId", eventId);
            payload.put("details", details);
            for (EntityObserver observer : observers) {
                observer.onEvent("EVENT_DELETED", payload);
            }
        }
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
}