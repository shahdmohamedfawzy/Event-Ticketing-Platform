package com.team23.eventticketing.contracts.dto;

import java.math.BigDecimal;

public class BookingSummaryDTO {
    private Long totalBookings;
    private Long completedBookings;
    private Long cancelledBookings;
    private BigDecimal totalSpent;
    private BigDecimal averageBookingAmount;

    public BookingSummaryDTO() {}

    public static BookingSummaryDTO empty() {
        BookingSummaryDTO dto = new BookingSummaryDTO();
        dto.setTotalBookings(0L);
        dto.setCompletedBookings(0L);
        dto.setCancelledBookings(0L);
        dto.setTotalSpent(BigDecimal.ZERO);
        dto.setAverageBookingAmount(BigDecimal.ZERO);
        return dto;
    }

    public Long getTotalBookings() { return totalBookings; }
    public void setTotalBookings(Long totalBookings) { this.totalBookings = totalBookings; }
    public Long getCompletedBookings() { return completedBookings; }
    public void setCompletedBookings(Long completedBookings) { this.completedBookings = completedBookings; }
    public Long getCancelledBookings() { return cancelledBookings; }
    public void setCancelledBookings(Long cancelledBookings) { this.cancelledBookings = cancelledBookings; }
    public BigDecimal getTotalSpent() { return totalSpent; }
    public void setTotalSpent(BigDecimal totalSpent) { this.totalSpent = totalSpent; }
    public BigDecimal getAverageBookingAmount() { return averageBookingAmount; }
    public void setAverageBookingAmount(BigDecimal averageBookingAmount) { this.averageBookingAmount = averageBookingAmount; }
}
