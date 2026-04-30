package com.team23.eventticketing.user.dto;

import java.time.Instant;
import java.util.Map;

public class UserActivityDTO {

    private String action;
    private Instant timestamp;
    private Map<String, Object> details;

    public UserActivityDTO() {}

    private UserActivityDTO(Builder builder) {
        this.action = builder.action;
        this.timestamp = builder.timestamp;
        this.details = builder.details;
    }

    public String getAction() {
        return action;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String action;
        private Instant timestamp;
        private Map<String, Object> details;

        public Builder action(String action) {
            this.action = action;
            return this;
        }

        public Builder timestamp(Instant timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder details(Map<String, Object> details) {
            this.details = details;
            return this;
        }

        public UserActivityDTO build() {
            return new UserActivityDTO(this);
        }
    }
}