package com.team23.eventticketing.sales.observer;

import java.util.Map;

public class EventFactory {

    public static MongoEvent createEvent(EventType type, Map<String, Object> params) {
        return switch (type) {
            case PAYMENT_AUDIT -> new PaymentAuditEvent(params);
            default -> throw new IllegalArgumentException("EventType " + type + " is not supported in sales-service");
        };
    }
}
