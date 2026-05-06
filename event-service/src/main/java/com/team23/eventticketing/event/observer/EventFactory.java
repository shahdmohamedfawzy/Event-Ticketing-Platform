package com.team23.eventticketing.event.observer;
import com.team23.eventticketing.observer.MongoEvent;

import java.util.Map;
public class EventFactory {
    public static MongoEvent createEvent(EventType type, Map<String, Object> params) {
        return switch (type) {
            case EVENT_ACTIVITY -> new EventActivityEvent(params);
            default -> throw new IllegalArgumentException("EventType " + type + " is not supported in event-service");
        };
    }
}