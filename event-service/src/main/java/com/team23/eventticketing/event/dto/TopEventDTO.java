package com.team23.eventticketing.event.dto;

public class TopEventDTO {
    private final Long eventId;
    private final String name;
    private final Double rating;
    private final Long totalBookings;

    private TopEventDTO(Builder builder) {
        this.eventId = builder.eventId;
        this.name = builder.name;
        this.rating = builder.rating;
        this.totalBookings = builder.totalBookings;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Long getEventId() {
        return eventId;
    }

    public String getName() {
        return name;
    }

    public Double getRating() {
        return rating;
    }

    public Long getTotalBookings() {
        return totalBookings;
    }

    public static class Builder {
        private Long eventId;
        private String name;
        private Double rating;
        private Long totalBookings;

        private Builder() {}

        public Builder eventId(Long eventId) {
            this.eventId = eventId;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder rating(Double rating) {
            this.rating = rating;
            return this;
        }

        public Builder totalBookings(Long totalBookings) {
            this.totalBookings = totalBookings;
            return this;
        }

        public TopEventDTO build() {
            return new TopEventDTO(this);
        }
    }
}