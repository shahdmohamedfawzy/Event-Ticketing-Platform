package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventSession;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.repository.EventSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class EventSessionService {

    @Autowired
    private EventSessionRepository eventSessionRepository;

    @Autowired
    private EventRepository eventRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String toJson(Map<String, Object> map) {
        if (map == null) return "{}";
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Error converting map to JSON", e);
        }
    }

    public EventSession createSession(Long eventId, EventSession session) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + eventId));

        LocalDateTime now = LocalDateTime.now();

        eventSessionRepository.saveSessionWithJsonb(
                session.getTitle(),
                session.getSpeaker(),
                session.getStartTime(),
                session.getEndTime(),
                session.getCapacity(),
                session.getVerified() != null ? session.getVerified() : false,
                toJson(session.getMetadata()),
                now,
                eventId
        );

        // Return the last inserted session for this event
        List<EventSession> sessions = eventSessionRepository.findByEventId(eventId);
        return sessions.get(sessions.size() - 1);
    }

    public List<EventSession> getSessionsByEventId(Long eventId) {
        return eventSessionRepository.findByEventId(eventId);
    }

    public EventSession getSessionById(Long sessionId) {
        return eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
    }

    public EventSession updateSession(Long sessionId, EventSession sessionDetails) {
        eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        eventSessionRepository.updateSessionWithJsonb(
                sessionId,
                sessionDetails.getTitle(),
                sessionDetails.getSpeaker(),
                sessionDetails.getStartTime(),
                sessionDetails.getEndTime(),
                sessionDetails.getCapacity(),
                sessionDetails.getVerified() != null ? sessionDetails.getVerified() : false,
                toJson(sessionDetails.getMetadata())
        );

        // Clear persistence context so we get fresh data
        eventSessionRepository.flush();
        return eventSessionRepository.findById(sessionId).orElseThrow();
    }

    public void deleteSession(Long sessionId) {
        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
        eventSessionRepository.delete(session);
    }
}