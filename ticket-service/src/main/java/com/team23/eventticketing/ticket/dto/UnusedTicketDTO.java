package com.team23.eventticketing.ticket.dto;

import java.time.LocalDateTime;

public class UnusedTicketDTO {
    private Long ticketId;
    private String attendeeName;
    private String ticketCode;
    private Long bookingId;
    private String eventName;
    private LocalDateTime eventDate;

    public UnusedTicketDTO() {}

    public UnusedTicketDTO(Long ticketId, String attendeeName, String ticketCode, Long bookingId, String eventName, LocalDateTime eventDate) {
        this.ticketId = ticketId;
        this.attendeeName = attendeeName;
        this.ticketCode = ticketCode;
        this.bookingId = bookingId;
        this.eventName = eventName;
        this.eventDate = eventDate;
    }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public String getAttendeeName() { return attendeeName; }
    public void setAttendeeName(String attendeeName) { this.attendeeName = attendeeName; }

    public String getTicketCode() { return ticketCode; }
    public void setTicketCode(String ticketCode) { this.ticketCode = ticketCode; }

    public Long getBookingId() { return bookingId; }
    public void setBookingId(Long bookingId) { this.bookingId = bookingId; }

    public String getEventName() { return eventName; }
    public void setEventName(String eventName) { this.eventName = eventName; }

    public LocalDateTime getEventDate() { return eventDate; }
    public void setEventDate(LocalDateTime eventDate) { this.eventDate = eventDate; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long ticketId;
        private String attendeeName;
        private String ticketCode;
        private Long bookingId;
        private String eventName;
        private LocalDateTime eventDate;

        public Builder ticketId(Long ticketId) { this.ticketId = ticketId; return this; }
        public Builder attendeeName(String attendeeName) { this.attendeeName = attendeeName; return this; }
        public Builder ticketCode(String ticketCode) { this.ticketCode = ticketCode; return this; }
        public Builder bookingId(Long bookingId) { this.bookingId = bookingId; return this; }
        public Builder eventName(String eventName) { this.eventName = eventName; return this; }
        public Builder eventDate(LocalDateTime eventDate) { this.eventDate = eventDate; return this; }

        public UnusedTicketDTO build() {
            UnusedTicketDTO dto = new UnusedTicketDTO();
            dto.ticketId = this.ticketId;
            dto.attendeeName = this.attendeeName;
            dto.ticketCode = this.ticketCode;
            dto.bookingId = this.bookingId;
            dto.eventName = this.eventName;
            dto.eventDate = this.eventDate;
            return dto;
        }
    }
}
