package com.team23.eventticketing.contracts.events;
public record PaymentFailedEvent(Long saleId, Long bookingId, String reason) {}
