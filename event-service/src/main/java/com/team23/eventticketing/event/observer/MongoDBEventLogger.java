package com.team23.eventticketing.event.observer;

import com.team23.eventticketing.event.model.EventActivityEvent;
import com.team23.eventticketing.event.repository.EventActivityRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public class MongoDBEventLogger implements EntityObserver {

    private static final Logger logger = LoggerFactory.getLogger(MongoDBEventLogger.class);
    private final EventActivityRepository repository;

    public MongoDBEventLogger(EventActivityRepository repository) {
        this.repository = repository;
    }

    @Override
    public void onEvent(String eventType, Object payload) {
        try {
            Map<String, Object> payloadMap = (Map<String, Object>) payload;
            Long eventId = (Long) payloadMap.get("eventId");
            Map<String, Object> details = (Map<String, Object>) payloadMap.getOrDefault("details", new HashMap<>());

            EventActivityEvent event = new EventActivityEvent(eventId, eventType, details);
            repository.save(event);
            logger.info("Logged event: {} for eventId: {}", eventType, eventId);
        } catch (Exception e) {
            // Catch any MongoDB exception and log as WARN - don't rethrow
            logger.warn("Failed to write to MongoDB for event type {}: {}", eventType, e.getMessage());
        }
    }
}