package com.team23.eventticketing.sales.adapter;

import com.team23.eventticketing.sales.dto.SaleAuditTrailDTO;
import com.team23.eventticketing.sales.observer.PaymentAuditEvent;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

@Component
public class MongoDocumentAdapter {

    private static final java.util.Set<String> PAYMENT_ACTIONS = java.util.Set.of(
            "CREATED", "COMPLETED", "FAILED", "REFUNDED", "REFUND_DENIED",
            "PROMOTION_APPLIED", "RETRY_ATTEMPTED"
    );

    public SaleAuditTrailDTO.AuditEventDTO adapt(PaymentAuditEvent source) {
        SaleAuditTrailDTO.AuditEventDTO dto = new SaleAuditTrailDTO.AuditEventDTO();
        dto.setAction(source.getAction());
        dto.setTimestamp(source.getTimestamp());
        dto.setDetails(source.getDetails());

        if (source.getAction() != null && PAYMENT_ACTIONS.contains(source.getAction())) {
            dto.setMethod(source.getMethod());
            dto.setAmount(source.getAmount());
        }
        return dto;
    }
}
