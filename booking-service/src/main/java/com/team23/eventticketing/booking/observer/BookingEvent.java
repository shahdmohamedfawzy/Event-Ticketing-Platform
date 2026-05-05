package com.team23.eventticketing.booking.observer;

import com.team23.eventticketing.observer.MongoEvent;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;
import java.util.Map;

@Document(collection = "booking_events")
public class BookingEvent implements MongoEvent {
    @Id private String id;
    private Long bookingId;
    private String action;
    private LocalDateTime timestamp;
    private Map<String, Object> details;

    public BookingEvent(Map<String, Object> params) {
        this.bookingId = params.get("bookingId") != null ? Long.valueOf(params.get("bookingId").toString()) : null;
        this.action    = (String) params.get("action");
        this.timestamp = LocalDateTime.now();
        this.details   = params;
    }

    @Override public String getId()                   { return id; }
    @Override public LocalDateTime getTimestamp()     { return timestamp; }
    @Override public String getAction()               { return action; }
    @Override public Map<String, Object> getDetails() { return details; }
    public Long getBookingId()                        { return bookingId; }
}
