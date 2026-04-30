package com.team23.eventticketing.user.observer;

import java.util.Map;

public class EventFactory {

    public static MongoEvent createEvent(EventType type, Map<String, Object> params) {
        return switch (type) {
            case AUTH -> new AuthEvent(params);
            default -> throw new IllegalArgumentException("Unsupported event type for user-service: " + type);
        };
    }
}
