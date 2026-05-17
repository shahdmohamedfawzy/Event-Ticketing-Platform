package com.team23.eventticketing.contracts.events;
public record BookingCancelledEvent(Long bookingId, Long userId, String reason) {}