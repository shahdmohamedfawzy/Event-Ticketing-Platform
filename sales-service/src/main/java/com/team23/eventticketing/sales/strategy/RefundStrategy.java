package com.team23.eventticketing.sales.strategy;

import com.team23.eventticketing.sales.model.TicketSale;

import java.time.LocalDateTime;

public interface RefundStrategy {
    RefundResult calculateRefund(TicketSale sale, RefundRequest request, LocalDateTime eventDate);
}
