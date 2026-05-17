package com.team23.eventticketing.event.observer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.Map;


@Component
public class MongoEventLogger implements EntityObserver {

    private static final Logger log = LoggerFactory.getLogger(MongoEventLogger.class);
    private static final EventType BOUND_TYPE = EventType.EVENT_ACTIVITY;
    private final MongoTemplate mongoTemplate;

    public MongoEventLogger(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void onEvent(String eventType, Object payload) {
        try {

            Map<String, Object> params = new HashMap<>();
            params.put("action", eventType);
            if (payload instanceof Map<?, ?> map) {
                map.forEach((k, v) -> params.put(k.toString(), v));
            } else {
                params.put("payload", payload != null ? payload.toString() : null);
            }
            com.team23.eventticketing.observer.MongoEvent eventToSave = EventFactory.createEvent(EventType.EVENT_ACTIVITY, params);
            mongoTemplate.save(eventToSave);

        } catch (Exception e) {
            log.warn("MongoEventLogger failed to persist event: {}", e.getMessage());
        }
    }
}
