package com.team23.eventticketing.sales.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class SaleAuditTrailDTO {

    private Long saleId;
    private List<AuditEventDTO> events;

    public SaleAuditTrailDTO() {}

    // --- Builder ---
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Long saleId;
        private List<AuditEventDTO> events;

        public Builder saleId(Long v)               { this.saleId = v; return this; }
        public Builder events(List<AuditEventDTO> v){ this.events = v; return this; }

        public SaleAuditTrailDTO build() {
            SaleAuditTrailDTO dto = new SaleAuditTrailDTO();
            dto.setSaleId(saleId);
            dto.setEvents(events);
            return dto;
        }
    }

    public static class AuditEventDTO {
        private String action;
        private LocalDateTime timestamp;
        private String method;
        private Double amount;
        private Map<String, Object> details;

        public AuditEventDTO() {}

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }
        public LocalDateTime getTimestamp() { return timestamp; }
        public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
        public String getMethod() { return method; }
        public void setMethod(String method) { this.method = method; }
        public Double getAmount() { return amount; }
        public void setAmount(Double amount) { this.amount = amount; }
        public Map<String, Object> getDetails() { return details; }
        public void setDetails(Map<String, Object> details) { this.details = details; }
    }

    public Long getSaleId() { return saleId; }
    public void setSaleId(Long saleId) { this.saleId = saleId; }
    public List<AuditEventDTO> getEvents() { return events; }
    public void setEvents(List<AuditEventDTO> events) { this.events = events; }
}
