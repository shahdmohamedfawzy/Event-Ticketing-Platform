package com.team23.eventticketing.event.controller;

import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.service.EventSessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/events/{eventId}/sessions")
public class EventSessionController {

    @Autowired
    private EventSessionService sessionService;

    // Create Session for an Event
    @PostMapping
    public ResponseEntity<EventSession> createSession(@PathVariable Long eventId, @RequestBody EventSession session) {
        EventSession createdSession = sessionService.createSession(eventId, session);
        return new ResponseEntity<>(createdSession, HttpStatus.CREATED);
    }

    // Get all Sessions for an Event
    @GetMapping
    public ResponseEntity<List<EventSession>> getSessionsByEventId(@PathVariable Long eventId) {
        List<EventSession> sessions = sessionService.getSessionsByEventId(eventId);
        return ResponseEntity.ok(sessions);
    }

    // Get Session by ID
    @GetMapping("/{sessionId}")
    public ResponseEntity<EventSession> getSessionById(@PathVariable Long sessionId) {
        EventSession session = sessionService.getSessionById(sessionId);
        return ResponseEntity.ok(session);
    }

    // Update Session
    @PutMapping("/{sessionId}")
    public ResponseEntity<EventSession> updateSession(@PathVariable Long sessionId, @RequestBody EventSession session) {
        EventSession updatedSession = sessionService.updateSession(sessionId, session);
        return ResponseEntity.ok(updatedSession);
    }

    // Delete Session
    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> deleteSession(@PathVariable Long sessionId) {
        sessionService.deleteSession(sessionId);
        return ResponseEntity.noContent().build();
    }
}