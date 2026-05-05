package com.team23.eventticketing.booking.dto;

public class BookingAnalyticsDTO {

    private long totalBookings;
    private long completedBookings;
    private long cancelledBookings;
    private double totalRevenue;
    private double averageBookingAmount;
    private double completionRate;

    private BookingAnalyticsDTO() {}

    public long getTotalBookings() { return totalBookings; }
    public long getCompletedBookings() { return completedBookings; }
    public long getCancelledBookings() { return cancelledBookings; }
    public double getTotalRevenue() { return totalRevenue; }
    public double getAverageBookingAmount() { return averageBookingAmount; }
    public double getCompletionRate() { return completionRate; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private long totalBookings;
        private long completedBookings;
        private long cancelledBookings;
        private double totalRevenue;
        private double averageBookingAmount;
        private double completionRate;

        public Builder totalBookings(long v) { this.totalBookings = v; return this; }
        public Builder completedBookings(long v) { this.completedBookings = v; return this; }
        public Builder cancelledBookings(long v) { this.cancelledBookings = v; return this; }
        public Builder totalRevenue(double v) { this.totalRevenue = v; return this; }
        public Builder averageBookingAmount(double v) { this.averageBookingAmount = v; return this; }
        public Builder completionRate(double v) { this.completionRate = v; return this; }

        public BookingAnalyticsDTO build() {
            BookingAnalyticsDTO dto = new BookingAnalyticsDTO();
            dto.totalBookings = this.totalBookings;
            dto.completedBookings = this.completedBookings;
            dto.cancelledBookings = this.cancelledBookings;
            dto.totalRevenue = this.totalRevenue;
            dto.averageBookingAmount = this.averageBookingAmount;
            dto.completionRate = this.completionRate;
            return dto;
        }
    }
}
