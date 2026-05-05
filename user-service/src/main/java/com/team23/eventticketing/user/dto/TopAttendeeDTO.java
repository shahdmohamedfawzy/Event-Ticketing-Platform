package com.team23.eventticketing.user.dto;

public class TopAttendeeDTO {

    private Long userId;
    private String name;
    private Double totalSpent;
    private Long bookingCount;

    public TopAttendeeDTO(Long userId, String name, Double totalSpent, Long bookingCount) {
        this.userId = userId;
        this.name = name;
        this.totalSpent = totalSpent;
        this.bookingCount = bookingCount;
    }
    private TopAttendeeDTO() {}
    public static Builder builder() {
        return new Builder();
    }
    public static class Builder {
        private Long userId;
        private String name;
        private Double totalSpent;
        private Long bookingCount;

        public Builder userId(Long userId) {
            this.userId = userId;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder totalSpent(Double totalSpent) {
            this.totalSpent = totalSpent;
            return this;
        }

        public Builder bookingCount(Long bookingCount) {
            this.bookingCount = bookingCount;
            return this;
        }

        public TopAttendeeDTO build() {
            TopAttendeeDTO dto = new TopAttendeeDTO();
            dto.userId = this.userId;
            dto.name = this.name;
            dto.totalSpent = this.totalSpent;
            dto.bookingCount = this.bookingCount;
            return dto;
        }
    }
    public Long getUserId() { return userId; }
    public String getName() { return name; }
    public Double getTotalSpent() { return totalSpent; }
    public Long getBookingCount() { return bookingCount; }
}
