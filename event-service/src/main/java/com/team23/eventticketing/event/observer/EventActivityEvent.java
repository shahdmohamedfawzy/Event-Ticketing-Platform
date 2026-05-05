package com.team23.eventticketing.event.observer;

import com.team23.eventticketing.observer.MongoEvent;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;
import java.util.Map;

@Document(collection = "event_events")
public class EventActivityEvent implements MongoEvent {
    @Id private String id;
    private Long eventId;
    private String action;
    private LocalDateTime timestamp;
    private Map<String, Object> details;

    public EventActivityEvent() {}

    public EventActivityEvent(Map<String, Object> params) {
        this.eventId   = params.get("eventId") != null ? Long.valueOf(params.get("eventId").toString()) : null;
        this.action    = (String) params.get("action");
        this.timestamp = LocalDateTime.now();
        this.details   = params;
    }

    @Override public String getId()                   { return id; }
    @Override public LocalDateTime getTimestamp()     { return timestamp; }
    @Override public String getAction()               { return action; }
    @Override public Map<String, Object> getDetails() { return details; }
    public Long getEventId()                          { return eventId; }

    public void setId(String id)                      { this.id = id; }
    public void setEventId(Long eventId)              { this.eventId = eventId; }
    public void setAction(String action)              { this.action = action; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public void setDetails(Map<String, Object> details) { this.details = details; }
}