package com.team23.eventticketing.booking.observer;
import com.team23.eventticketing.observer.MongoEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.Map;
@Component
public class MongoEventLogger implements EntityObserver {
    private static final Logger log = LoggerFactory.getLogger(MongoEventLogger.class);
    private static final EventType BOUND_TYPE = EventType.BOOKING;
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
            MongoEvent event = EventFactory.createEvent(BOUND_TYPE, params);
            Object saved = mongoTemplate.save(event);
            log.info("MongoEventLogger persisted {} to db={} collection=booking_events id={}",
                    eventType,
                    mongoTemplate.getDb().getName(),
                    saved instanceof MongoEvent me ? me.getId() : "?");
        } catch (Exception e) {
            log.warn("MongoEventLogger failed to persist event {}: {}", eventType, e.getMessage(), e);
        }
    }
}
