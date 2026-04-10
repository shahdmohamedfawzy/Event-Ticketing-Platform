package com.team23.eventticketing.event.dto;

import com.team23.eventticketing.event.model.EventSession;
import java.util.List;

public class EventSessionAlertDTO {
    private Long eventId;
    private String eventName;
    private String eventStatus;
    private List<EventSession> unverifiedSessions;
    private int unverifiedCount;

    public EventSessionAlertDTO(Long eventId, String eventName, String eventStatus,
                                List<EventSession> unverifiedSessions) {
        this.eventId = eventId;
        this.eventName = eventName;
        this.eventStatus = eventStatus;
        this.unverifiedSessions = unverifiedSessions;
        this.unverifiedCount = unverifiedSessions.size();
    }

    public Long getEventId() { return eventId; }
    public String getEventName() { return eventName; }
    public String getEventStatus() { return eventStatus; }
    public List<EventSession> getUnverifiedSessions() { return unverifiedSessions; }
    public int getUnverifiedCount() { return unverifiedCount; }
}