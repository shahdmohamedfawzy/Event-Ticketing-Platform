package com.team23.eventticketing.sales.dto;

public class TierRevenueDTO {
    private String tier;
    private Double totalRevenue;
    private Long saleCount;
    private Long ticketsSold;
    private Double averageRevenuePerSale;

    private TierRevenueDTO() {}

    public String getTier()                      { return tier; }
    public Double getTotalRevenue()              { return totalRevenue; }
    public Long getSaleCount()                   { return saleCount; }
    public Long getTicketsSold()                 { return ticketsSold; }
    public Double getAverageRevenuePerSale()     { return averageRevenuePerSale; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String tier;
        private Double totalRevenue;
        private Long saleCount;
        private Long ticketsSold;
        private Double averageRevenuePerSale;

        private Builder() {}

        public Builder tier(String tier) {
            this.tier = tier;
            return this;
        }

        public Builder totalRevenue(Double totalRevenue) {
            this.totalRevenue = totalRevenue;
            return this;
        }

        public Builder saleCount(Long saleCount) {
            this.saleCount = saleCount;
            return this;
        }

        public Builder ticketsSold(Long ticketsSold) {
            this.ticketsSold = ticketsSold;
            return this;
        }

        public Builder averageRevenuePerSale(Double averageRevenuePerSale) {
            this.averageRevenuePerSale = averageRevenuePerSale;
            return this;
        }

        public TierRevenueDTO build() {
            TierRevenueDTO dto = new TierRevenueDTO();
            dto.tier                  = this.tier;
            dto.totalRevenue          = this.totalRevenue;
            dto.saleCount             = this.saleCount;
            dto.ticketsSold           = this.ticketsSold;
            dto.averageRevenuePerSale = this.averageRevenuePerSale;
            return dto;
        }
    }
}
