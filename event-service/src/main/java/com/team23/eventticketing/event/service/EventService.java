package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import com.team23.eventticketing.event.dto.RateEventRequest;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.dto.RateEventRequest;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.model.UserRef;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.model.EventCategory;
import com.team23.eventticketing.event.model.EventCategory;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.model.UserRef;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.dto.TopEventDTO;
import com.team23.eventticketing.event.repository.EventSessionRepository;
import com.team23.eventticketing.event.repository.UserRefRepository;
import jakarta.persistence.PersistenceContext;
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
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import java.util.stream.Collectors;
import jakarta.persistence.EntityManager;



import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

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
        event.setCreatedAt(LocalDateTime.now());
        eventRepository.saveWithJsonb(
                event.getName(),
                event.getVenue(),
                event.getCategory().toString(),
                event.getStatus().toString(),
                event.getRating(),
                event.getTotalRatings(),
                event.getEventDate(),
                event.getCreatedAt(),
                toJson(event.getDetails())
        );
        List<Event> allEvents = eventRepository.findAll();
        if (!allEvents.isEmpty()) {
            return allEvents.get(allEvents.size() - 1);
        }
        return event;
    }

    public List<Event> getAllEvents() {
        return eventRepository.findAll();
    }

    public Optional<Event> getEventById(Long id) {
        return eventRepository.findById(id);
    }

    public Event updateEvent(Long id, Event eventDetails) {
        eventRepository.updateWithJsonb(
                id,
                eventDetails.getName(),
                eventDetails.getVenue(),
                eventDetails.getCategory().toString(),
                eventDetails.getStatus().toString(),
                eventDetails.getRating(),
                eventDetails.getTotalRatings(),
                eventDetails.getEventDate(),
                toJson(eventDetails.getDetails())
        );
        return eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
    }

    public void deleteEvent(Long id) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
        eventRepository.delete(event);
    }

    // ADDED FOR S2-F6: Get top rated events report
    public List<TopEventDTO> getTopRatedEvents(int limit) {
        // Validate limit - if less than 1, use default 10
        int validLimit = limit < 1 ? 10 : limit;

        List<Object[]> results = eventRepository.findTopRatedEventsWithBookingCount(validLimit);

        return results.stream()
                .map(row -> new TopEventDTO(
                        ((Number) row[0]).longValue(),  // eventId
                        (String) row[1],                 // name
                        ((Number) row[2]).doubleValue(), // rating
                        ((Number) row[3]).longValue()    // totalBookings
                ))
                .collect(Collectors.toList());
}
    // ADDED FOR S2-F5: Search events by JSONB details key-value and optional status
    public List<Event> searchEventsByDetails(String key, String value, String status) {
        // Validate key and value are not blank
        if (key == null || key.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Key parameter is required");
        }
        if (value == null || value.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Value parameter is required");
        }

        // Validate status if provided
        if (status != null && !status.trim().isEmpty()) {
            try {
                EventStatus.valueOf(status.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status. Valid values: UPCOMING, ONGOING, COMPLETED, CANCELLED");
            }
        }

        // If status is empty or null, pass null to query
        String statusParam = (status == null || status.trim().isEmpty()) ? null : status.toUpperCase();

        return eventRepository.searchByDetailsKeyValueAndStatus(key, value, statusParam);
}
    // ADDED FOR S2-F4: Update event status with cancellation validation
    @Transactional
    public void updateEventStatus(Long id, String status) {
        // Find event or throw 404
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + id));

        // Validate status
        EventStatus newStatus;
        try {
            newStatus = EventStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status. Valid values: UPCOMING, ONGOING, COMPLETED, CANCELLED");
        }

        // If changing to CANCELLED, check for active bookings
        if (newStatus == EventStatus.CANCELLED) {
            long activeBookingsCount = eventRepository.countActiveBookingsByEventId(id);
            if (activeBookingsCount > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot cancel event: There are active bookings for this event");
            }
        }

        // Update only the status using native query (avoid JSONB issues)
        eventRepository.updateStatusOnly(id, newStatus.toString());
       public List<Event> searchEvents(EventCategory category, LocalDate startDate, LocalDate endDate) {
    LocalDateTime start = startDate != null ? startDate.atStartOfDay() : null;
    LocalDateTime end = endDate != null ? endDate.atTime(LocalTime.MAX) : null;
    return eventRepository.searchEvents(category, start, end);
}

  public EventRevenueDTO getEventRevenue(Long id, LocalDate startDate, LocalDate endDate) {
    Event event = eventRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + id));

    LocalDateTime start = startDate.atStartOfDay();
    LocalDateTime end = endDate.atTime(LocalTime.MAX);

    System.out.println("=== REVENUE DEBUG ===");
    System.out.println("Event ID: " + id);
    System.out.println("Start: " + start);
    System.out.println("End: " + end);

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

    return new EventRevenueDTO(
            event.getId(),
            event.getName(),
            totalBookings,
            totalRevenue,
            averageBookingAmount
    );
}

    @Transactional
public Event updateEventDetails(Long id, Map<String, Object> detailsUpdate) {
    Event event = eventRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));

    Map<String, Object> mergedDetails = new HashMap<>();
    if (event.getDetails() != null) {
        mergedDetails.putAll(event.getDetails());
    }
    mergedDetails.putAll(detailsUpdate);

    eventRepository.updateWithJsonb(
            event.getId(),
            event.getName(),
            event.getVenue(),
            event.getCategory().toString(),
            event.getStatus().toString(),
            event.getRating(),
            event.getTotalRatings(),
            event.getEventDate(),
            toJson(mergedDetails)
    );

    return eventRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
}

    public List<EventSessionAlertDTO> getEventsWithUnverifiedSessions() {
        List<Event> events = eventRepository.findEventsWithUnverifiedSessions();

        return events.stream().map(event -> {
            List<EventSession> unverified = event.getEventSessions().stream()
                    .filter(s -> !Boolean.TRUE.equals(s.getVerified()))
                    .collect(Collectors.toList());

            return new EventSessionAlertDTO(
                    event.getId(),
                    event.getName(),
                    event.getStatus().toString(),
                    unverified
            );
        }).collect(Collectors.toList());
    }

    @Transactional
    public Event verifySession(Long eventId, Long sessionId, Long verifiedBy) {

        // Find event — 404 if not found
        eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Event not found with id: " + eventId));

        // Find session — 404 if not found
        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Session not found with id: " + sessionId));

        // Session must belong to this event — 400 if not
        if (!session.getEvent().getId().equals(eventId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Session does not belong to the specified event");
        }

        // Session startTime must be in the future — 400 if in the past
        if (session.getStartTime().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cannot verify a session that has already started or passed");
        }

        // verifiedBy must be an existing ADMIN user — 403 if not
        UserRef verifier = userRefRepository.findById(verifiedBy)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Verifier user not found"));

        if (!"ADMIN".equals(verifier.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only ADMIN users can verify sessions");
        }

        // Build updated metadata map
        Map<String, Object> metadata = session.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>();
        }
        metadata.put("verifiedAt", LocalDateTime.now().toString());
        metadata.put("verifiedBy", verifiedBy);

        // Detach session from persistence context so Hibernate won't auto-flush it
        entityManager.detach(session);

        // Native SQL update — avoids Hibernate touching JSONB column
        try {
            String metadataJson = objectMapper.writeValueAsString(metadata);
            eventSessionRepository.updateVerification(sessionId, true, metadataJson);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize metadata", e);
        }

        // Return updated event with all sessions
        return eventRepository.findById(eventId).orElseThrow();
    }
    public void rateEvent(Long eventId, RateEventRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        if (request.getRating() < 1 || request.getRating() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rating must be between 1 and 5");
        }

        BookingRef booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (!eventId.equals(booking.getEventId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking does not reference this event");
        }

        if (!"COMPLETED".equals(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking is not completed");
        }

        int newTotalRatings = event.getTotalRatings() + 1;
        double newRating = ((event.getRating() * event.getTotalRatings()) + request.getRating())
                / newTotalRatings;

        eventRepository.updateRating(eventId, newRating, newTotalRatings);
    }
}