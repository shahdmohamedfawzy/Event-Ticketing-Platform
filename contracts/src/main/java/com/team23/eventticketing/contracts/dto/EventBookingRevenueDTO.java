package com.team23.eventticketing.contracts.dto;

import java.math.BigDecimal;

public class EventBookingRevenueDTO {
    private Long totalBookings;
    private BigDecimal totalRevenue;
    private BigDecimal averageBookingAmount;

    public EventBookingRevenueDTO() {}

    public Long getTotalBookings() { return totalBookings; }
    public void setTotalBookings(Long totalBookings) { this.totalBookings = totalBookings; }
    public BigDecimal getTotalRevenue() { return totalRevenue; }
    public void setTotalRevenue(BigDecimal totalRevenue) { this.totalRevenue = totalRevenue; }
    public BigDecimal getAverageBookingAmount() { return averageBookingAmount; }
    public void setAverageBookingAmount(BigDecimal averageBookingAmount) { this.averageBookingAmount = averageBookingAmount; }
}
