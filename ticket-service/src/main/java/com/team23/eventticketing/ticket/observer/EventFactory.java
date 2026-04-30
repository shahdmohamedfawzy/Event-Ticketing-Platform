package com.team23.eventticketing.ticket.observer;

import java.util.Map;

public class EventFactory {

    public static MongoEvent createEvent(EventType type, Map<String, Object> params) {
        return switch (type) {
            case TICKET -> new TicketEvent(params);
            default -> throw new IllegalArgumentException("EventType " + type + " is not supported in ticket-service");
        };
    }
}
