package com.team23.eventticketing.ticket.dto;

public class NearbyTicketDTO {

    private Long ticketId;
    private String attendeeName;
    private Long bookingId;
    private String eventName;
    private Double eventLat;
    private Double eventLon;
    private Double distanceKm;

    public NearbyTicketDTO() {
    }

    public NearbyTicketDTO(Long ticketId, String attendeeName, Long bookingId,
                           String eventName, Double eventLat, Double eventLon, Double distanceKm) {
        this.ticketId = ticketId;
        this.attendeeName = attendeeName;
        this.bookingId = bookingId;
        this.eventName = eventName;
        this.eventLat = eventLat;
        this.eventLon = eventLon;
        this.distanceKm = distanceKm;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long ticketId;
        private String attendeeName;
        private Long bookingId;
        private String eventName;
        private Double eventLat;
        private Double eventLon;
        private Double distanceKm;

        public Builder ticketId(Long ticketId) { this.ticketId = ticketId; return this; }
        public Builder attendeeName(String attendeeName) { this.attendeeName = attendeeName; return this; }
        public Builder bookingId(Long bookingId) { this.bookingId = bookingId; return this; }
        public Builder eventName(String eventName) { this.eventName = eventName; return this; }
        public Builder eventLat(Double eventLat) { this.eventLat = eventLat; return this; }
        public Builder eventLon(Double eventLon) { this.eventLon = eventLon; return this; }
        public Builder distanceKm(Double distanceKm) { this.distanceKm = distanceKm; return this; }

        public NearbyTicketDTO build() {
            return new NearbyTicketDTO(ticketId, attendeeName, bookingId, eventName, eventLat, eventLon, distanceKm);
        }
    }

    public Long getTicketId() {
        return ticketId;
    }

    public void setTicketId(Long ticketId) {
        this.ticketId = ticketId;
    }

    public String getAttendeeName() {
        return attendeeName;
    }

    public void setAttendeeName(String attendeeName) {
        this.attendeeName = attendeeName;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public String getEventName() {
        return eventName;
    }

    public void setEventName(String eventName) {
        this.eventName = eventName;
    }

    public Double getEventLat() {
        return eventLat;
    }

    public void setEventLat(Double eventLat) {
        this.eventLat = eventLat;
    }

    public Double getEventLon() {
        return eventLon;
    }

    public void setEventLon(Double eventLon) {
        this.eventLon = eventLon;
    }

    public Double getDistanceKm() {
        return distanceKm;
    }

    public void setDistanceKm(Double distanceKm) {
        this.distanceKm = distanceKm;
    }
}