package com.team23.eventticketing.contracts.events;
public record BookingPlacedEvent(Long bookingId, Long userId, Long eventId) {}
