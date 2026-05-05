package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.config.CacheUtils;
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

    @Autowired
    private CacheUtils cacheUtils;

    @Autowired
    private ObjectMapper objectMapper;

    // CACHE: Invalidate Session cache AND related Event/Feature caches
    private void invalidateCaches(Long sessionId, Long eventId) {
        if (sessionId != null) {
            cacheUtils.evict("event-service::session::" + sessionId);
        }
        if (eventId != null) {
            cacheUtils.evict("event-service::event::" + eventId);
        }
        // A session update might change S2-F9 (unverified sessions list)
        cacheUtils.evictByPattern("event-service::S2-*");
    }

    // CACHE: Helper to read from Redis
    private <T> T getFromCacheClass(String key, Class<T> clazz) {
        String cached = (String) cacheUtils.get(key);
        if (cached != null) {
            try { return objectMapper.readValue(cached, clazz); }
            catch (Exception e) { /* Ignore and fallback to DB */ }
        }
        return null;
    }

    // CACHE: Helper to save to Redis
    private void putInCache(String key, Object value, long ttlSeconds) {
        try { cacheUtils.put(key, objectMapper.writeValueAsString(value), ttlSeconds); }
        catch (Exception e) { /* Ignore */ }
    }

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
        EventSession createdSession = sessions.get(sessions.size() - 1);

        invalidateCaches(createdSession.getId(), eventId);

        return createdSession;
    }

    public List<EventSession> getSessionsByEventId(Long eventId) {
        return eventSessionRepository.findByEventId(eventId);
    }

    public EventSession getSessionById(Long sessionId) {
        String key = "event-service::session::" + sessionId;
        EventSession cached = getFromCacheClass(key, EventSession.class);
        if (cached != null) return cached;

        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        putInCache(key, session, 900);
        return session;
    }

    public EventSession updateSession(Long sessionId, EventSession sessionDetails) {
        EventSession existing = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        // Capture parent eventId BEFORE updating
        Long eventId = existing.getEvent().getId();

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
        EventSession updatedSession = eventSessionRepository.findById(sessionId).orElseThrow();

        invalidateCaches(sessionId, eventId);

        return updatedSession;
    }

    public void deleteSession(Long sessionId) {
        EventSession session = eventSessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));

        // Capture parent eventId BEFORE deleting
        Long eventId = session.getEvent().getId();
        eventSessionRepository.delete(session);

        invalidateCaches(sessionId, eventId);
    }
}