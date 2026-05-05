package com.team23.eventticketing.user.dto;

public class UserBookingSummaryDTO {
    private Long userId;
    private String name;
    private Integer totalBookings;
    private Integer completedBookings;
    private Integer cancelledBookings;
    private Double totalSpent;
    private Double averageBookingAmount;

    public UserBookingSummaryDTO() {}

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Integer getTotalBookings() { return totalBookings; }
    public void setTotalBookings(Integer totalBookings) { this.totalBookings = totalBookings; }

    public Integer getCompletedBookings() { return completedBookings; }
    public void setCompletedBookings(Integer completedBookings) { this.completedBookings = completedBookings; }

    public Integer getCancelledBookings() { return cancelledBookings; }
    public void setCancelledBookings(Integer cancelledBookings) { this.cancelledBookings = cancelledBookings; }

    public Double getTotalSpent() { return totalSpent; }
    public void setTotalSpent(Double totalSpent) { this.totalSpent = totalSpent; }

    public Double getAverageBookingAmount() { return averageBookingAmount; }
    public void setAverageBookingAmount(Double averageBookingAmount) { this.averageBookingAmount = averageBookingAmount; }

    // ── Builder ──────────────────────────────────────────────────────────────
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long userId;
        private String name;
        private Integer totalBookings;
        private Integer completedBookings;
        private Integer cancelledBookings;
        private Double totalSpent;
        private Double averageBookingAmount;

        public Builder userId(Long userId) { this.userId = userId; return this; }
        public Builder name(String name) { this.name = name; return this; }
        public Builder totalBookings(Integer totalBookings) { this.totalBookings = totalBookings; return this; }
        public Builder completedBookings(Integer completedBookings) { this.completedBookings = completedBookings; return this; }
        public Builder cancelledBookings(Integer cancelledBookings) { this.cancelledBookings = cancelledBookings; return this; }
        public Builder totalSpent(Double totalSpent) { this.totalSpent = totalSpent; return this; }
        public Builder averageBookingAmount(Double averageBookingAmount) { this.averageBookingAmount = averageBookingAmount; return this; }

        public UserBookingSummaryDTO build() {
            UserBookingSummaryDTO dto = new UserBookingSummaryDTO();
            dto.setUserId(this.userId);
            dto.setName(this.name);
            dto.setTotalBookings(this.totalBookings);
            dto.setCompletedBookings(this.completedBookings);
            dto.setCancelledBookings(this.cancelledBookings);
            dto.setTotalSpent(this.totalSpent);
            dto.setAverageBookingAmount(this.averageBookingAmount);
            return dto;
        }
    }
}