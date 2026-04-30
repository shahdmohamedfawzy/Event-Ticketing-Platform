package com.team23.eventticketing.sales.dto;

public class TierRevenueDTO {
    private String tier;
    private Double totalRevenue;
    private Long saleCount;
    private Long ticketsSold;
    private Double averageRevenuePerSale;

    public TierRevenueDTO() {}

    public TierRevenueDTO(String tier, Double totalRevenue, Long saleCount,
                          Long ticketsSold, Double averageRevenuePerSale) {
        this.tier = tier;
        this.totalRevenue = totalRevenue;
        this.saleCount = saleCount;
        this.ticketsSold = ticketsSold;
        this.averageRevenuePerSale = averageRevenuePerSale;
    }

    public String getTier() { return tier; }
    public void setTier(String tier) { this.tier = tier; }

    public Double getTotalRevenue() { return totalRevenue; }
    public void setTotalRevenue(Double totalRevenue) { this.totalRevenue = totalRevenue; }

    public Long getSaleCount() { return saleCount; }
    public void setSaleCount(Long saleCount) { this.saleCount = saleCount; }

    public Long getTicketsSold() { return ticketsSold; }
    public void setTicketsSold(Long ticketsSold) { this.ticketsSold = ticketsSold; }

    public Double getAverageRevenuePerSale() { return averageRevenuePerSale; }
    public void setAverageRevenuePerSale(Double averageRevenuePerSale) { this.averageRevenuePerSale = averageRevenuePerSale; }
}