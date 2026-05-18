package com.team23.eventticketing.contracts.dto;

import java.time.LocalDateTime;

public class EventTicketSummaryDTO {

    // Compatibility fields (existing sales-service consumer relies on these)
    private Long totalTicketsSold;
    private Long usedCount;

    // M3 / S4-EVENTS extended fields (locally computed in ticket-service)
    private Long eventId;
    private Long totalTickets;
    private Long usedTickets;
    private Long validTickets;
    private Double attendanceRate;
    private LocalDateTime lastCheckIn;

    public EventTicketSummaryDTO() {}

    public Long getTotalTicketsSold() { return totalTicketsSold; }
    public void setTotalTicketsSold(Long totalTicketsSold) { this.totalTicketsSold = totalTicketsSold; }

    public Long getUsedCount() { return usedCount; }
    public void setUsedCount(Long usedCount) { this.usedCount = usedCount; }

    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }

    public Long getTotalTickets() { return totalTickets; }
    public void setTotalTickets(Long totalTickets) { this.totalTickets = totalTickets; }

    public Long getUsedTickets() { return usedTickets; }
    public void setUsedTickets(Long usedTickets) { this.usedTickets = usedTickets; }

    public Long getValidTickets() { return validTickets; }
    public void setValidTickets(Long validTickets) { this.validTickets = validTickets; }

    public Double getAttendanceRate() { return attendanceRate; }
    public void setAttendanceRate(Double attendanceRate) { this.attendanceRate = attendanceRate; }

    public LocalDateTime getLastCheckIn() { return lastCheckIn; }
    public void setLastCheckIn(LocalDateTime lastCheckIn) { this.lastCheckIn = lastCheckIn; }
}
