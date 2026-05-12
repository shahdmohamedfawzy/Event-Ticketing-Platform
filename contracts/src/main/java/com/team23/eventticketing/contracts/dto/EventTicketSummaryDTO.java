package com.team23.eventticketing.contracts.dto;

public class EventTicketSummaryDTO {
    private Long totalTicketsSold;
    private Long usedCount;

    public EventTicketSummaryDTO() {}

    public Long getTotalTicketsSold() { return totalTicketsSold; }
    public void setTotalTicketsSold(Long totalTicketsSold) { this.totalTicketsSold = totalTicketsSold; }
    public Long getUsedCount() { return usedCount; }
    public void setUsedCount(Long usedCount) { this.usedCount = usedCount; }
}
