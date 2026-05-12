package com.team23.eventticketing.contracts.events;
public record EventRatedEvent(Long eventId, Long bookingId, Double rating, Long userId) {}
