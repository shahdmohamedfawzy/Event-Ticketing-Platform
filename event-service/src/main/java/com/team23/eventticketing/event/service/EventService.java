package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.dto.RateEventRequest;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.dto.RateEventRequest;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.BookingRef;
import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.model.UserRef;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.repository.EventSessionRepository;
import com.team23.eventticketing.event.repository.UserRefRepository;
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

import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import java.util.stream.Collectors;
import jakarta.persistence.EntityManager;




import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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

      //feature 3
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

    //System.out.println("Result length: " + result.length);
    //for (int i = 0; i < result.length; i++) {
    //    System.out.println("result[" + i + "] = " + result[i] + " | type: " + (result[i] != null ? result[i].getClass().getName() : "null"));
    //}

    // Handle both cases — single row or array of rows
    Object[] row;
    if (result[0] instanceof Object[]) {
       // System.out.println("result is array of arrays");
        row = (Object[]) result[0];
    } else {
        //System.out.println("result is flat array");
        row = result;
    }

    Integer totalBookings = ((Number) row[0]).intValue();
    Double totalRevenue = ((Number) row[1]).doubleValue();
    Double averageBookingAmount = ((Number) row[2]).doubleValue();

    //System.out.println("totalBookings: " + totalBookings);
    //System.out.println("totalRevenue: " + totalRevenue);
    //System.out.println("averageBookingAmount: " + averageBookingAmount);
    //System.out.println("=== CHECKING BOOKINGS ===");
//List<Object[]> allBookings = eventRepository.debugBookings(id);
//for (Object[] b : allBookings) {
    //System.out.println("booking event_id=" + b[0] + " status=" + b[1] + " amount=" + b[2] + " date=" + b[3]);
//}
    //System.out.println("=== END DEBUG ===");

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

}