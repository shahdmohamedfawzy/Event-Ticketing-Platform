package com.team23.eventticketing.user.observer;

import java.util.Map;

public class EventFactory {

    public static MongoEvent createEvent(EventType type, Map<String, Object> params) {
        return switch (type) {
            case AUTH            -> new AuthEvent(params);
            case EVENT_ACTIVITY  -> new EventActivityEvent(params);
            case BOOKING         -> new BookingEvent(params);
            case TICKET          -> new TicketEvent(params);
            case PAYMENT_AUDIT   -> new PaymentAuditEvent(params);
        };
    }
}
