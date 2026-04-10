package com.team23.eventticketing.ticket.dto;

import java.util.List;

public class BatchTicketRequest {

    private Long bookingId;
    private List<CreateTicketRequest> tickets;

    public BatchTicketRequest() {
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public List<CreateTicketRequest> getTickets() {
        return tickets;
    }

    public void setTickets(List<CreateTicketRequest> tickets) {
        this.tickets = tickets;
    }
}