package com.team23.eventticketing.sales.strategy;

import com.team23.eventticketing.sales.model.TicketSale;

import java.time.LocalDateTime;

public class PartialWindowRefundStrategy implements RefundStrategy {

    @Override
    public RefundResult calculateRefund(TicketSale sale, RefundRequest request, LocalDateTime eventDate) {
        return new RefundResult(
                sale.getAmount().multiply(java.math.BigDecimal.valueOf(0.5)).doubleValue(),
                "partial_refund",
                "PartialWindowRefundStrategy"
        );
    }
}

