package com.team23.eventticketing.contracts.events;
public record TicketStatusChangedEvent(Long ticketId, Long bookingId, String newStatus) {}
