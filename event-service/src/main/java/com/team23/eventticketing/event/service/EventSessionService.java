package com.team23.eventticketing.event.service;

import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.repository.EventSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class EventSessionService {

    @Autowired
    private EventSessionRepository eventSessionRepository;

    @Autowired
    private EventRepository eventRepository;

    // Create Session for an Event
    public EventSession createSession(Long eventId, EventSession session) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + eventId));

        session.setEvent(event);
        session.setCreatedAt(LocalDateTime.now());
        return eventSessionRepository.save(session);
    }

    // Get all Sessions for an Event
    public List<EventSession> getSessionsByEventId(Long eventId) {
        return eventSessionRepository.findByEventId(eventId);
    }

    // Get Session by ID
    public EventSession getSessionById(Long sessionId) {
        return eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
    }

    // Update Session
    public EventSession updateSession(Long sessionId, EventSession sessionDetails) {
        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        session.setTitle(sessionDetails.getTitle());
        session.setSpeaker(sessionDetails.getSpeaker());
        session.setStartTime(sessionDetails.getStartTime());
        session.setEndTime(sessionDetails.getEndTime());
        session.setCapacity(sessionDetails.getCapacity());
        session.setVerified(sessionDetails.getVerified());
        session.setMetadata(sessionDetails.getMetadata());

        return eventSessionRepository.save(session);
    }

    // Delete Session
    public void deleteSession(Long sessionId) {
        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
        eventSessionRepository.delete(session);
    }
}