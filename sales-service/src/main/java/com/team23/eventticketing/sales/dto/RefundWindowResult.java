package com.team23.eventticketing.sales.dto;

import com.team23.eventticketing.sales.model.TicketSale;

public class RefundWindowResult {
    private final TicketSale ticketSale;
    private final boolean denied;
    private final String denialReason;

    private RefundWindowResult(TicketSale ticketSale, boolean denied, String denialReason) {
        this.ticketSale = ticketSale;
        this.denied = denied;
        this.denialReason = denialReason;
    }

    public static RefundWindowResult success(TicketSale sale) {
        return new RefundWindowResult(sale, false, null);
    }

    public static RefundWindowResult denied(String reason) {
        return new RefundWindowResult(null, true, reason);
    }

    public TicketSale getTicketSale() { return ticketSale; }
    public boolean isDenied() { return denied; }
    public String getDenialReason() { return denialReason; }
}
