package com.team23.eventticketing.booking.observer;
import com.team23.eventticketing.observer.MongoEvent;

import java.util.Map;
public class EventFactory {
    public static MongoEvent createEvent(EventType type, Map<String, Object> params) {
        return switch (type) {
            case BOOKING -> new BookingEvent(params);
            default -> throw new IllegalArgumentException("EventType " + type + " is not supported in booking-service");
        };
    }
}