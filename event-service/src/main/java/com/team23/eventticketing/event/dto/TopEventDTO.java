package com.team23.eventticketing.event.dto;

public class TopEventDTO {
    private Long eventId;
    private String name;
    private Double rating;
    private Long totalBookings;

    public TopEventDTO(Long eventId, String name, Double rating, Long totalBookings) {
        this.eventId = eventId;
        this.name = name;
        this.rating = rating;
        this.totalBookings = totalBookings;
    }

    // Getters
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

    // Setters
    public void setEventId(Long eventId) {
        this.eventId = eventId;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setRating(Double rating) {
        this.rating = rating;
    }

    public void setTotalBookings(Long totalBookings) {
        this.totalBookings = totalBookings;
    }
}