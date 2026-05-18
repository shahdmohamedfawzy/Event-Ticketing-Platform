package com.team23.eventticketing.event.controller;

import com.team23.eventticketing.event.dto.*;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventCategory;
import com.team23.eventticketing.event.model.EventSearchDocument;
import com.team23.eventticketing.event.service.EventService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
public class EventController {

    @Autowired
    private EventService eventService;

    // Create Event
    @PostMapping
    public ResponseEntity<Event> createEvent(@RequestBody Event event) {
        Event createdEvent = eventService.createEvent(event);
        return new ResponseEntity<>(createdEvent, HttpStatus.CREATED);
    }

    // Get all Events
    @GetMapping
    public ResponseEntity<List<Event>> getAllEvents() {
        List<Event> events = eventService.getAllEvents();
        return ResponseEntity.ok(events);
    }

    // [S2-F6] Top Rated Events Report — MUST be before /{id}
    @GetMapping("/reports/top-rated")
    public ResponseEntity<List<TopEventDTO>> getTopRatedEvents(
            @RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity.ok(eventService.getTopRatedEvents(limit));
    }

    // [S2-F5] Filter Events by Detail Attribute — MUST be before /{id}
    @GetMapping("/details/search")
    public ResponseEntity<List<Event>> searchEventsByDetails(
            @RequestParam String key,
            @RequestParam String value,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(eventService.searchEventsByDetails(key, value, status));
    }

    // [S2-F1] Search Events by Category and Date Range — MUST be before /{id}
    @GetMapping("/search")
    public ResponseEntity<List<Event>> searchEvents(
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(eventService.searchEvents(category, startDate, endDate));
    }

    // [S2-F10] Full-Text Event Search — MUST be before /{id}
    @GetMapping("/search/full-text")
    public ResponseEntity<List<EventSearchDocument>> searchEventsFullText(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String venue,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Double minRating,
            @RequestParam(required = false) Double maxRating) {
        return ResponseEntity.ok(eventService.searchEventsFullText(
                query, category, venue, status, startDate, endDate, minRating, maxRating));
    }

    // [S2-F9] Get Events with Unverified Sessions — MUST be before /{id}
    @GetMapping("/sessions/unverified")
    public ResponseEntity<List<EventSessionAlertDTO>> getEventsWithUnverifiedSessions() {
        return ResponseEntity.ok(eventService.getEventsWithUnverifiedSessions());
    }

    // Get Event by ID
    @GetMapping("/{id}")
    public ResponseEntity<Event> getEventById(@PathVariable Long id) {
        Event event = eventService.getEventById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
        return ResponseEntity.ok(event);
    }

    // Update Event
    @PutMapping("/{id}")
    public ResponseEntity<Event> updateEvent(@PathVariable Long id, @RequestBody Event event) {
        Event updatedEvent = eventService.updateEvent(id, event);
        return ResponseEntity.ok(updatedEvent);
    }

    // Delete Event
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteEvent(@PathVariable Long id) {
        eventService.deleteEvent(id);
        return ResponseEntity.noContent().build();
    }

    // [S2-F4] Update Event Status
    @PutMapping("/{id}/status")
    public ResponseEntity<Void> updateEventStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> requestBody) {
        String status = requestBody.get("status");
        if (status == null || status.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status is required in request body");
        }
        eventService.updateEventStatus(id, status);
        return ResponseEntity.ok().build();
    }

    // [S2-F3] Get Event Booking Revenue Summary
    @GetMapping("/{id}/revenue")
    public ResponseEntity<EventRevenueDTO> getEventRevenue(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(eventService.getEventRevenue(id, startDate, endDate));
    }

    // [S2-F2] Update Event Details (JSONB Partial Update)
    @PutMapping("/{id}/details")
    public ResponseEntity<Event> updateEventDetails(
            @PathVariable Long id,
            @RequestBody Map<String, Object> detailsUpdate) {
        return ResponseEntity.ok(eventService.updateEventDetails(id, detailsUpdate));
    }

    // [S2-F8] Verify Event Session
    @PutMapping("/{eventId}/sessions/{sessionId}/verify")
    public ResponseEntity<Event> verifySession(
            @PathVariable Long eventId,
            @PathVariable Long sessionId,
            @RequestBody VerifySessionRequest request) {
        return ResponseEntity.ok(eventService.verifySession(eventId, sessionId, request.getVerifiedBy()));
    }

    // [S2-F7] Rate an Event After Attendance
    @PostMapping("/{id}/rate")
    public ResponseEntity<Void> rateEvent(
            @PathVariable Long id,
            @RequestBody RateEventRequest request) {
        eventService.rateEvent(id, request);
        return ResponseEntity.ok().build();
    }

    // [S2-F12] Get Event Performance Dashboard
    @GetMapping("/{id}/dashboard")
    public ResponseEntity<EventDashboardDTO> getEventDashboard(@PathVariable Long id) {
        return ResponseEntity.ok(eventService.getEventDashboard(id));
    }

    // Exposed for Feign: average session capacity
    @GetMapping("/{id}/sessions/avg-capacity")
    public ResponseEntity<com.team23.eventticketing.contracts.dto.AvgCapacityDTO> getAvgCapacity(@PathVariable Long id) {
        return ResponseEntity.ok(eventService.getAvgCapacity(id));
    }

    // Exposed for Feign: venue coordinates from details JSONB
    @GetMapping("/{id}/venue-coords")
    public ResponseEntity<com.team23.eventticketing.contracts.dto.VenueCoordsDTO> getVenueCoords(@PathVariable Long id) {
        return ResponseEntity.ok(eventService.getVenueCoords(id));
    }

    // [S2-F11] Index Event for Search (Explicit endpoint)
    @PostMapping("/{id}/index")
    public ResponseEntity<Void> indexEvent(@PathVariable Long id) {
        try {
            eventService.indexEvent(id, "explicit");
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            if (e.getMessage().contains("not found")) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<String> handleNotFound(RuntimeException ex) {
        if (ex instanceof org.springframework.web.server.ResponseStatusException) {
            org.springframework.web.server.ResponseStatusException rse =
                    (org.springframework.web.server.ResponseStatusException) ex;
            return ResponseEntity.status(rse.getStatusCode()).body(rse.getReason());
        }
        if (ex.getMessage() != null && ex.getMessage().contains("not found")) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ex.getMessage());
    }
}