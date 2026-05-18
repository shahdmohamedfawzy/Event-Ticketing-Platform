package com.team23.eventticketing.sales.strategy;

import com.team23.eventticketing.sales.model.TicketSale;

import java.time.Duration;
import java.time.LocalDateTime;

public class RefundStrategySelector {

    public RefundStrategy select(TicketSale sale, LocalDateTime eventDate) {
        long hoursUntilEvent = Duration.between(LocalDateTime.now(), eventDate).toHours();

        if (hoursUntilEvent > 48) {
            return new FullWindowRefundStrategy();
        } else if (hoursUntilEvent > 24) {
            return new PartialWindowRefundStrategy();
        } else {
            return new NoRefundStrategy();
        }
    }
}
