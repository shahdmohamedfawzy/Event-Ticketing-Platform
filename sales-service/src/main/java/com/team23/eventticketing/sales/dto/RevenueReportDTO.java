package com.team23.eventticketing.sales.dto;

public class RevenueReportDTO {

    private Double totalRevenue;
    private Long totalTransactions;
    private Double averageSale;
    private Double refundedAmount;
    private Long refundCount;

    public RevenueReportDTO() {}

    public RevenueReportDTO(Double totalRevenue, Long totalTransactions, Double averageSale,
                            Double refundedAmount, Long refundCount) {
        this.totalRevenue = totalRevenue;
        this.totalTransactions = totalTransactions;
        this.averageSale = averageSale;
        this.refundedAmount = refundedAmount;
        this.refundCount = refundCount;
    }

    // --- Builder ---
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Double totalRevenue;
        private Long totalTransactions;
        private Double averageSale;
        private Double refundedAmount;
        private Long refundCount;

        public Builder totalRevenue(Double v)       { this.totalRevenue = v; return this; }
        public Builder totalTransactions(Long v)    { this.totalTransactions = v; return this; }
        public Builder averageSale(Double v)        { this.averageSale = v; return this; }
        public Builder refundedAmount(Double v)     { this.refundedAmount = v; return this; }
        public Builder refundCount(Long v)          { this.refundCount = v; return this; }

        public RevenueReportDTO build() {
            return new RevenueReportDTO(totalRevenue, totalTransactions, averageSale, refundedAmount, refundCount);
        }
    }

    public Double getTotalRevenue() { return totalRevenue; }
    public void setTotalRevenue(Double totalRevenue) { this.totalRevenue = totalRevenue; }
    public Long getTotalTransactions() { return totalTransactions; }
    public void setTotalTransactions(Long totalTransactions) { this.totalTransactions = totalTransactions; }
    public Double getAverageSale() { return averageSale; }
    public void setAverageSale(Double averageSale) { this.averageSale = averageSale; }
    public Double getRefundedAmount() { return refundedAmount; }
    public void setRefundedAmount(Double refundedAmount) { this.refundedAmount = refundedAmount; }
    public Long getRefundCount() { return refundCount; }
    public void setRefundCount(Long refundCount) { this.refundCount = refundCount; }
}
