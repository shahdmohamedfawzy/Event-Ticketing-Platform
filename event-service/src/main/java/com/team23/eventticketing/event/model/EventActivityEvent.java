package com.team23.eventticketing.event.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.Map;

@Document(collection = "event_events")
public class EventActivityEvent implements MongoDBEvent {

    @Id
    private String id;
    private Long eventId;
    private String action;
    private LocalDateTime timestamp;
    private Map<String, Object> details;

    public EventActivityEvent() {}

    public EventActivityEvent(Long eventId, String action, Map<String, Object> details) {
        this.eventId = eventId;
        this.action = action;
        this.timestamp = LocalDateTime.now();
        this.details = details;
    }

    @Override
    public String getId() { return id; }

    @Override
    public LocalDateTime getTimestamp() { return timestamp; }

    @Override
    public String getAction() { return action; }

    @Override
    public Map<String, Object> getDetails() { return details; }

    // Additional getters/setters
    public void setId(String id) { this.id = id; }
    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }
    public void setAction(String action) { this.action = action; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public void setDetails(Map<String, Object> details) { this.details = details; }
}