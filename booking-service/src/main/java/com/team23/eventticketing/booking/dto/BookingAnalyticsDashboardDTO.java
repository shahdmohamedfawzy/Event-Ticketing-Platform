package com.team23.eventticketing.booking.dto;

import java.util.Map;

public class BookingAnalyticsDashboardDTO {

    private long totalBookings;
    private double totalRevenue;
    private double averageBookingValue;
    private double conversionRate;
    private Map<String, Long> bookingsByStatus;

    private BookingAnalyticsDashboardDTO() {}

    public long getTotalBookings() { return totalBookings; }
    public double getTotalRevenue() { return totalRevenue; }
    public double getAverageBookingValue() { return averageBookingValue; }
    public double getConversionRate() { return conversionRate; }
    public Map<String, Long> getBookingsByStatus() { return bookingsByStatus; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private long totalBookings;
        private double totalRevenue;
        private double averageBookingValue;
        private double conversionRate;
        private Map<String, Long> bookingsByStatus;

        public Builder totalBookings(long v) { this.totalBookings = v; return this; }
        public Builder totalRevenue(double v) { this.totalRevenue = v; return this; }
        public Builder averageBookingValue(double v) { this.averageBookingValue = v; return this; }
        public Builder conversionRate(double v) { this.conversionRate = v; return this; }
        public Builder bookingsByStatus(Map<String, Long> v) { this.bookingsByStatus = v; return this; }

        public BookingAnalyticsDashboardDTO build() {
            BookingAnalyticsDashboardDTO dto = new BookingAnalyticsDashboardDTO();
            dto.totalBookings = this.totalBookings;
            dto.totalRevenue = this.totalRevenue;
            dto.averageBookingValue = this.averageBookingValue;
            dto.conversionRate = this.conversionRate;
            dto.bookingsByStatus = this.bookingsByStatus;
            return dto;
        }
    }
}