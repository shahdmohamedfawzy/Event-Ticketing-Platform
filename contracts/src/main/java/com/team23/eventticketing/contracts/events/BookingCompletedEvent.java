package com.team23.eventticketing.contracts.events;
public record BookingCompletedEvent(Long bookingId, Long userId, Long eventId, Double totalAmount) {}
