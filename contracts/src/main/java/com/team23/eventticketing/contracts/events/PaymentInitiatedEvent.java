package com.team23.eventticketing.contracts.events;
import java.math.BigDecimal;
public record PaymentInitiatedEvent(Long saleId, Long bookingId, BigDecimal amount) {}
