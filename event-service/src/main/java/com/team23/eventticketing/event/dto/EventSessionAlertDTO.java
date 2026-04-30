package com.team23.eventticketing.event.dto;

import com.team23.eventticketing.event.model.EventSession;
import java.util.List;

public class EventSessionAlertDTO {

    private final Long eventId;
    private final String eventName;
    private final String eventStatus;
    private final List<EventSession> unverifiedSessions;
    private final int unverifiedCount;

    private EventSessionAlertDTO(Builder builder) {
        this.eventId = builder.eventId;
        this.eventName = builder.eventName;
        this.eventStatus = builder.eventStatus;
        this.unverifiedSessions = builder.unverifiedSessions;
        this.unverifiedCount = (builder.unverifiedSessions != null) ? builder.unverifiedSessions.size() : 0;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Long getEventId() { return eventId; }
    public String getEventName() { return eventName; }
    public String getEventStatus() { return eventStatus; }
    public List<EventSession> getUnverifiedSessions() { return unverifiedSessions; }
    public int getUnverifiedCount() { return unverifiedCount; }

    public static class Builder {
        private Long eventId;
        private String eventName;
        private String eventStatus;
        private List<EventSession> unverifiedSessions;

        private Builder() {}

        public Builder eventId(Long eventId) {
            this.eventId = eventId;
            return this;
        }

        public Builder eventName(String eventName) {
            this.eventName = eventName;
            return this;
        }

        public Builder eventStatus(String eventStatus) {
            this.eventStatus = eventStatus;
            return this;
        }

        public Builder unverifiedSessions(List<EventSession> unverifiedSessions) {
            this.unverifiedSessions = unverifiedSessions;
            return this;
        }

        public EventSessionAlertDTO build() {
            return new EventSessionAlertDTO(this);
        }
    }
}