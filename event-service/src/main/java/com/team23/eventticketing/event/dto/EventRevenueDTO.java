package com.team23.eventticketing.event.dto;

public class EventRevenueDTO {
    private Long eventId;
    private String name;
    private Integer totalBookings;
    private Double totalRevenue;
    private Double averageBookingAmount;

    public EventRevenueDTO(Long eventId, String name, Integer totalBookings, Double totalRevenue, Double averageBookingAmount) {
        this.eventId = eventId;
        this.name = name;
        this.totalBookings = totalBookings;
        this.totalRevenue = totalRevenue;
        this.averageBookingAmount = averageBookingAmount;
    }

    public Long getEventId() { return eventId; }
    public String getName() { return name; }
    public Integer getTotalBookings() { return totalBookings; }
    public Double getTotalRevenue() { return totalRevenue; }
    public Double getAverageBookingAmount() { return averageBookingAmount; }
    
}
