package com.team23.eventticketing.contracts.events;
import java.math.BigDecimal;
public record PaymentCompletedEvent(Long saleId, Long bookingId, BigDecimal amount) {}
