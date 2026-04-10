package com.team23.eventticketing.ticket.dto;

import java.time.LocalDateTime;

public class EventAttendanceSummaryDTO {
    private Long eventId;
    private Integer totalTickets;
    private Integer usedTickets;
    private Integer validTickets;
    private Double attendanceRate;
    private LocalDateTime lastCheckIn;

    public EventAttendanceSummaryDTO(Long eventId, Integer totalTickets, Integer usedTickets, Integer validTickets, LocalDateTime lastCheckIn) {
        this.eventId = eventId;
        this.totalTickets = totalTickets;
        this.usedTickets = usedTickets;
        this.validTickets = validTickets;
        this.lastCheckIn = lastCheckIn;
        this.attendanceRate = (totalTickets > 0) ? (usedTickets * 100.0 / totalTickets) : 0.0;
    }

    public Long getEventId() {
        return eventId;
    }

    public void setEventId(Long eventId) {
        this.eventId = eventId;
    }

    public Integer getTotalTickets() {
        return totalTickets;
    }

    public void setTotalTickets(Integer totalTickets) {
        this.totalTickets = totalTickets;
    }

    public Integer getUsedTickets() {
        return usedTickets;
    }

    public void setUsedTickets(Integer usedTickets) {
        this.usedTickets = usedTickets;
    }

    public Integer getValidTickets() {
        return validTickets;
    }

    public void setValidTickets(Integer validTickets) {
        this.validTickets = validTickets;
    }

    public Double getAttendanceRate() {
        return attendanceRate;
    }

    public void setAttendanceRate(Double attendanceRate) {
        this.attendanceRate = attendanceRate;
    }

    public LocalDateTime getLastCheckIn() {
        return lastCheckIn;
    }

    public void setLastCheckIn(LocalDateTime lastCheckIn) {
        this.lastCheckIn = lastCheckIn;
    }
}
