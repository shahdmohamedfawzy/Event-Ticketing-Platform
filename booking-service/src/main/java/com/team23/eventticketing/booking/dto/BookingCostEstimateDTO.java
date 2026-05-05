package com.team23.eventticketing.booking.dto;

public class BookingCostEstimateDTO {

    private Double ticketCost;
    private Double serviceFee;
    private Double estimatedTotal;
    private Double demandMultiplier;

    private BookingCostEstimateDTO() {}

    public Double getTicketCost() { return ticketCost; }
    public Double getServiceFee() { return serviceFee; }
    public Double getEstimatedTotal() { return estimatedTotal; }
    public Double getDemandMultiplier() { return demandMultiplier; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Double ticketCost;
        private Double serviceFee;
        private Double estimatedTotal;
        private Double demandMultiplier;

        public Builder ticketCost(Double v) { this.ticketCost = v; return this; }
        public Builder serviceFee(Double v) { this.serviceFee = v; return this; }
        public Builder estimatedTotal(Double v) { this.estimatedTotal = v; return this; }
        public Builder demandMultiplier(Double v) { this.demandMultiplier = v; return this; }

        public BookingCostEstimateDTO build() {
            BookingCostEstimateDTO dto = new BookingCostEstimateDTO();
            dto.ticketCost = this.ticketCost;
            dto.serviceFee = this.serviceFee;
            dto.estimatedTotal = this.estimatedTotal;
            dto.demandMultiplier = this.demandMultiplier;
            return dto;
        }
    }
}
