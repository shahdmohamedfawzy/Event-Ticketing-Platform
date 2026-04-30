package com.team23.eventticketing.event.dto;

public class EventRevenueDTO {

    private final Long eventId;
    private final String name;
    private final Integer totalBookings;
    private final Double totalRevenue;
    private final Double averageBookingAmount;

    private EventRevenueDTO(Builder builder) {
        this.eventId = builder.eventId;
        this.name = builder.name;
        this.totalBookings = builder.totalBookings;
        this.totalRevenue = builder.totalRevenue;
        this.averageBookingAmount = builder.averageBookingAmount;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Long getEventId() { return eventId; }
    public String getName() { return name; }
    public Integer getTotalBookings() { return totalBookings; }
    public Double getTotalRevenue() { return totalRevenue; }
    public Double getAverageBookingAmount() { return averageBookingAmount; }

    public static class Builder {
        private Long eventId;
        private String name;
        private Integer totalBookings;
        private Double totalRevenue;
        private Double averageBookingAmount;

        private Builder() {}

        public Builder eventId(Long eventId) {
            this.eventId = eventId;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder totalBookings(Integer totalBookings) {
            this.totalBookings = totalBookings;
            return this;
        }

        public Builder totalRevenue(Double totalRevenue) {
            this.totalRevenue = totalRevenue;
            return this;
        }

        public Builder averageBookingAmount(Double averageBookingAmount) {
            this.averageBookingAmount = averageBookingAmount;
            return this;
        }

        public EventRevenueDTO build() {
            return new EventRevenueDTO(this);
        }
    }
}