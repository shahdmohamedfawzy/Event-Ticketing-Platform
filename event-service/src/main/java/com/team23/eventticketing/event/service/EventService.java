package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import com.team23.eventticketing.event.dto.RateEventRequest;
import com.team23.eventticketing.event.dto.TopEventDTO;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventCategory;
import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.model.EventStatus;
import com.team23.eventticketing.event.model.UserRef;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.repository.EventSessionRepository;
import com.team23.eventticketing.event.repository.UserRefRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.rest.webmvc.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.Comparator;

@Service
public class EventService {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private EventSessionRepository eventSessionRepository;

    @Autowired
    private UserRefRepository userRefRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String toJson(Map<String, Object> map) {
        if (map == null) return null;
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Error converting map to JSON", e);
        }
    }

    public Event createEvent(Event event) {
        return eventRepository.save(event);
    }
    public List<Event> getAllEvents() {
        return eventRepository.findAll();
    }

    public Optional<Event> getEventById(Long id) {
        return eventRepository.findById(id);
    }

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

        return eventRepository.save(existing);
    }
    public void deleteEvent(Long id) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
        eventRepository.delete(event);
    }

    // ── [S2-F1] Search Events by Category and Date Range ─────────────────────
    public List<Event> searchEvents(EventCategory category, LocalDate startDate, LocalDate endDate) {
        LocalDateTime start = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime end = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        return eventRepository.findAll().stream()
                .filter(event -> category == null || event.getCategory() == category)
                .filter(event -> start == null || !event.getEventDate().isBefore(start))
                .filter(event -> end == null || !event.getEventDate().isAfter(end))
                .sorted(Comparator.comparing(Event::getEventDate))
                .collect(Collectors.toList());
    }

    @Transactional
    public Event updateEventDetails(Long id, Map<String, Object> detailsUpdate) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));

        Map<String, Object> mergedDetails = new HashMap<>();
        if (event.getDetails() != null) {
            mergedDetails.putAll(event.getDetails());
        }
        if (detailsUpdate != null) {
            mergedDetails.putAll(detailsUpdate);
        }

        event.setDetails(mergedDetails);
        return eventRepository.save(event);

    }

    // ── [S2-F3] Get Event Booking Revenue Summary ─────────────────────────────
    public EventRevenueDTO getEventRevenue(Long id, LocalDate startDate, LocalDate endDate) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + id));

        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);

        Object[] result = eventRepository.getRevenueSummary(id, start, end);

        Object[] row;
        if (result[0] instanceof Object[]) {
            row = (Object[]) result[0];
        } else {
            row = result;
        }

        Integer totalBookings = ((Number) row[0]).intValue();
        Double totalRevenue = ((Number) row[1]).doubleValue();
        Double averageBookingAmount = ((Number) row[2]).doubleValue();

        return EventRevenueDTO.builder()
                .eventId(event.getId())
                .name(event.getName())
                .totalBookings(totalBookings)
                .totalRevenue(totalRevenue)
                .averageBookingAmount(averageBookingAmount)
                .build();
    }

    // ── [S2-F4] Update Event Status ───────────────────────────────────────────
    @Transactional
    public void updateEventStatus(Long id, String status) {
        eventRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Event not found with id: " + id));

        EventStatus newStatus;
        try {
            newStatus = EventStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid status. Valid values: UPCOMING, ONGOING, COMPLETED, CANCELLED");
        }

        if (newStatus == EventStatus.CANCELLED) {
            long activeBookingsCount = eventRepository.countActiveBookingsByEventId(id);
            if (activeBookingsCount > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Cannot cancel event: There are active bookings for this event");
            }
        }

        eventRepository.updateStatusOnly(id, newStatus.toString());
    }

    // ── [S2-F5] Filter Events by Detail Attribute (JSONB) ────────────────────
    public List<Event> searchEventsByDetails(String key, String value, String status) {
        if (key == null || key.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Key parameter is required");
        }
        if (value == null || value.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Value parameter is required");
        }

        if (status != null && !status.trim().isEmpty()) {
            try {
                EventStatus.valueOf(status.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Invalid status. Valid values: UPCOMING, ONGOING, COMPLETED, CANCELLED");
            }
        }

        String statusParam = (status == null || status.trim().isEmpty()) ? null : status.toUpperCase();
        return eventRepository.searchByDetailsKeyValueAndStatus(key, value, statusParam);
    }

    // ── [S2-F6] Top Rated Events Report ──────────────────────────────────────
    public List<TopEventDTO> getTopRatedEvents(int limit) {
        int validLimit = limit < 1 ? 10 : limit;
        List<Object[]> results = eventRepository.findTopRatedEventsWithBookingCount(validLimit);

        return results.stream()
                .map(row -> TopEventDTO.builder()
                        .eventId(((Number) row[0]).longValue())
                        .name((String) row[1])
                        .rating(((Number) row[2]).doubleValue())
                        .totalBookings(((Number) row[3]).longValue())
                        .build()
                )
                .collect(Collectors.toList());
    }

    // ── [S2-F7] Rate an Event After Attendance ────────────────────────────────
    @Transactional
    public void rateEvent(Long eventId, RateEventRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Event not found"));

        if (request.getRating() < 1 || request.getRating() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Rating must be between 1 and 5");
        }

        BookingRef booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found"));

        if (!eventId.equals(booking.getEventId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking does not reference this event");
        }

        if (!"COMPLETED".equals(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking is not completed");
        }

        int newTotalRatings = event.getTotalRatings() + 1;
        double newRating = ((event.getRating() * event.getTotalRatings()) + request.getRating())
                / newTotalRatings;

        eventRepository.updateRating(eventId, newRating, newTotalRatings);
    }

    // ── [S2-F8] Verify Event Session ──────────────────────────────────────────
    @Transactional
    public Event verifySession(Long eventId, Long sessionId, Long verifiedBy) {

        eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Event not found with id: " + eventId));

        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Session not found with id: " + sessionId));

        if (!session.getEvent().getId().equals(eventId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Session does not belong to the specified event");
        }

        if (session.getStartTime().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cannot verify a session that has already started or passed");
        }

        UserRef verifier = userRefRepository.findById(verifiedBy)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Verifier user not found"));

        if (!"ADMIN".equals(verifier.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only ADMIN users can verify sessions");
        }

        // Read metadata BEFORE clearing context
        Map<String, Object> metadata = session.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>();
        }
        metadata.put("verifiedAt", LocalDateTime.now().toString());
        metadata.put("verifiedBy", verifiedBy);

        // Serialize to JSON BEFORE clearing context
        String metadataJson;
        try {
            metadataJson = objectMapper.writeValueAsString(metadata);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize metadata", e);
        }

        // Clear entire persistence context to avoid detached entity issues
        entityManager.clear();

        // Native SQL update
        eventSessionRepository.updateVerification(sessionId, true, metadataJson);

        // Return updated event with all sessions
        return eventRepository.findById(eventId).orElseThrow();
    }

    // ── [S2-F9] Get Events with Unverified Sessions ───────────────────────────
    public List<EventSessionAlertDTO> getEventsWithUnverifiedSessions() {
        List<Event> events = eventRepository.findEventsWithUnverifiedSessions();

        return events.stream().map(event -> {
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
    }
}