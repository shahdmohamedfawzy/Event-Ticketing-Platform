package com.team23.eventticketing.sales.strategy;

import com.team23.eventticketing.sales.model.TicketSale;

import java.time.LocalDateTime;

public class FullWindowRefundStrategy implements RefundStrategy {

    @Override
    public RefundResult calculateRefund(TicketSale sale, RefundRequest request, LocalDateTime eventDate) {
        return new RefundResult(
                sale.getAmount().doubleValue(),
                "full_refund",
                "FullWindowRefundStrategy"
        );
    }
}

