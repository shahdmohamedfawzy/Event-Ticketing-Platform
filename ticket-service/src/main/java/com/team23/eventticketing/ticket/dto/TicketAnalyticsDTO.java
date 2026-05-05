package com.team23.eventticketing.ticket.dto;

import java.util.Map;

public class TicketAnalyticsDTO {

    private Long totalIssued;
    private Long usedCount;
    private Long validCount;
    private Long expiredCount;
    private Long cancelledCount;
    private Double attendanceRate;
    private Map<String, Long> ticketsByStatus;

    public TicketAnalyticsDTO() {}

    public Long getTotalIssued() { return totalIssued; }
    public void setTotalIssued(Long totalIssued) { this.totalIssued = totalIssued; }

    public Long getUsedCount() { return usedCount; }
    public void setUsedCount(Long usedCount) { this.usedCount = usedCount; }

    public Long getValidCount() { return validCount; }
    public void setValidCount(Long validCount) { this.validCount = validCount; }

    public Long getExpiredCount() { return expiredCount; }
    public void setExpiredCount(Long expiredCount) { this.expiredCount = expiredCount; }

    public Long getCancelledCount() { return cancelledCount; }
    public void setCancelledCount(Long cancelledCount) { this.cancelledCount = cancelledCount; }

    public Double getAttendanceRate() { return attendanceRate; }
    public void setAttendanceRate(Double attendanceRate) { this.attendanceRate = attendanceRate; }

    public Map<String, Long> getTicketsByStatus() { return ticketsByStatus; }
    public void setTicketsByStatus(Map<String, Long> ticketsByStatus) { this.ticketsByStatus = ticketsByStatus; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long totalIssued;
        private Long usedCount;
        private Long validCount;
        private Long expiredCount;
        private Long cancelledCount;
        private Double attendanceRate;
        private Map<String, Long> ticketsByStatus;

        public Builder totalIssued(Long totalIssued) { this.totalIssued = totalIssued; return this; }
        public Builder usedCount(Long usedCount) { this.usedCount = usedCount; return this; }
        public Builder validCount(Long validCount) { this.validCount = validCount; return this; }
        public Builder expiredCount(Long expiredCount) { this.expiredCount = expiredCount; return this; }
        public Builder cancelledCount(Long cancelledCount) { this.cancelledCount = cancelledCount; return this; }
        public Builder attendanceRate(Double attendanceRate) { this.attendanceRate = attendanceRate; return this; }
        public Builder ticketsByStatus(Map<String, Long> ticketsByStatus) { this.ticketsByStatus = ticketsByStatus; return this; }

        public TicketAnalyticsDTO build() {
            TicketAnalyticsDTO dto = new TicketAnalyticsDTO();
            dto.totalIssued = this.totalIssued;
            dto.usedCount = this.usedCount;
            dto.validCount = this.validCount;
            dto.expiredCount = this.expiredCount;
            dto.cancelledCount = this.cancelledCount;
            dto.attendanceRate = this.attendanceRate;
            dto.ticketsByStatus = this.ticketsByStatus;
            return dto;
        }
    }
}
