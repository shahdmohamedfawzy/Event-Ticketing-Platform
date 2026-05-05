package com.team23.eventticketing.user.observer;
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
    private static final EventType BOUND_TYPE = EventType.AUTH;
    private final MongoTemplate mongoTemplate;
    public MongoEventLogger(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }
    @Override
    public void onEvent(String eventType, Object payload) {
        try {
            System.out.println("MONGO LOGGER HIT eventType=" + eventType + ", payload=" + payload);

            Map<String, Object> params = new HashMap<>();
            params.put("action", eventType);

            if (payload instanceof Map<?, ?> map) {
                map.forEach((k, v) -> params.put(k.toString(), v));
            } else {
                params.put("payload", payload != null ? payload.toString() : null);
            }

            MongoEvent event = EventFactory.createEvent(BOUND_TYPE, params);

            System.out.println("MONGO EVENT CLASS=" + event.getClass().getName());
            System.out.println("MONGO DB NAME=" + mongoTemplate.getDb().getName());

            mongoTemplate.save(event);

            System.out.println("MONGO SAVE DONE");
        } catch (Exception e) {
            System.out.println("MONGO SAVE FAILED=" + e.getMessage());
            log.warn("MongoEventLogger failed to persist event: {}", e.getMessage());
        }
    }
}
