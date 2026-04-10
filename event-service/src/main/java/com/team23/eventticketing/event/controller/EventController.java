package com.team23.eventticketing.event.controller;

import com.team23.eventticketing.event.dto.RateEventRequest;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventCategory;
import com.team23.eventticketing.event.service.EventService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import com.team23.eventticketing.event.dto.VerifySessionRequest;
import java.util.Map;
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import com.team23.eventticketing.event.dto.VerifySessionRequest;
import java.util.Map;
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import com.team23.eventticketing.event.dto.VerifySessionRequest;


import java.util.Map;
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import com.team23.eventticketing.event.dto.VerifySessionRequest;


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

        @GetMapping("/{id}/revenue")
public ResponseEntity<EventRevenueDTO> getEventRevenue(
        @PathVariable Long id,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

    return ResponseEntity.ok(eventService.getEventRevenue(id, startDate, endDate));
}

    @PutMapping("/{id}/details")
public ResponseEntity<Event> updateEventDetails(
        @PathVariable Long id,
        @RequestBody Map<String, Object> detailsUpdate) {
    Event updatedEvent = eventService.updateEventDetails(id, detailsUpdate);
    return ResponseEntity.ok(updatedEvent);
}

@ExceptionHandler(RuntimeException.class)
public ResponseEntity<String> handleNotFound(RuntimeException ex) {
    if (ex.getMessage().contains("not found")) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ex.getMessage());
}

    @GetMapping("/sessions/unverified")
    public ResponseEntity<List<EventSessionAlertDTO>> getEventsWithUnverifiedSessions() {
        return ResponseEntity.ok(eventService.getEventsWithUnverifiedSessions());
    }

    @PutMapping("/{eventId}/sessions/{sessionId}/verify")
    public ResponseEntity<Event> verifySession(@PathVariable Long eventId,
                                               @PathVariable Long sessionId,
                                               @RequestBody VerifySessionRequest request) {
        return ResponseEntity.ok(eventService.verifySession(eventId, sessionId, request.getVerifiedBy()));
    }
    @PostMapping("/{id}/rate")
    public ResponseEntity<Void> rateEvent(@PathVariable Long id,
                                          @RequestBody RateEventRequest request) {
        eventService.rateEvent(id, request);
        return ResponseEntity.ok().build();
    }


    //feature 1
    @GetMapping("/search")
public ResponseEntity<List<Event>> searchEvents(
        @RequestParam(required = false) EventCategory category,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
    List<Event> events = eventService.searchEvents(category, startDate, endDate);
    return ResponseEntity.ok(events);
}

        @GetMapping("/{id}/revenue")
public ResponseEntity<EventRevenueDTO> getEventRevenue(
        @PathVariable Long id,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

    return ResponseEntity.ok(eventService.getEventRevenue(id, startDate, endDate));
}

    @PutMapping("/{id}/details")
public ResponseEntity<Event> updateEventDetails(
        @PathVariable Long id,
        @RequestBody Map<String, Object> detailsUpdate) {
    Event updatedEvent = eventService.updateEventDetails(id, detailsUpdate);
    return ResponseEntity.ok(updatedEvent);
}

@ExceptionHandler(RuntimeException.class)
public ResponseEntity<String> handleNotFound(RuntimeException ex) {
    if (ex.getMessage().contains("not found")) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ex.getMessage());
}

    @GetMapping("/sessions/unverified")
    public ResponseEntity<List<EventSessionAlertDTO>> getEventsWithUnverifiedSessions() {
        return ResponseEntity.ok(eventService.getEventsWithUnverifiedSessions());
    }

    @PutMapping("/{eventId}/sessions/{sessionId}/verify")
    public ResponseEntity<Event> verifySession(@PathVariable Long eventId,
                                               @PathVariable Long sessionId,
                                               @RequestBody VerifySessionRequest request) {
        return ResponseEntity.ok(eventService.verifySession(eventId, sessionId, request.getVerifiedBy()));
    }
    @PostMapping("/{id}/rate")
    public ResponseEntity<Void> rateEvent(@PathVariable Long id,
                                          @RequestBody RateEventRequest request) {
        eventService.rateEvent(id, request);
        return ResponseEntity.ok().build();
    }
}