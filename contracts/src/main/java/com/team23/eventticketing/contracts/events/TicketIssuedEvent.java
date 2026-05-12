package com.team23.eventticketing.contracts.events;
public record TicketIssuedEvent(Long ticketId, Long bookingId, String attendeeName, String ticketCode) {}
