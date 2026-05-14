package com.team23.eventticketing.contracts.events;
import java.math.BigDecimal;
public record BookingCancelledEvent(Long bookingId, Long userId, Long eventId, String reason, BigDecimal totalAmount) {}
