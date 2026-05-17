package com.team23.eventticketing.sales.observer;

import com.team23.eventticketing.observer.MongoEvent;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;
import java.util.Map;

@Document(collection = "payment_audit_trail")
public class PaymentAuditEvent implements MongoEvent {
    @Id private String id;
    private Long saleId;
    private String action;
    private String method;
    private Double amount;
    private LocalDateTime timestamp;
    private Map<String, Object> details;

    public PaymentAuditEvent() {}

    public PaymentAuditEvent(Map<String, Object> params) {
        this.saleId    = params.get("saleId") != null ? Long.valueOf(params.get("saleId").toString()) : null;
        this.action    = (String) params.get("action");
        this.method    = (String) params.get("method");
        this.amount    = params.get("amount") != null ? Double.valueOf(params.get("amount").toString()) : null;
        this.timestamp = LocalDateTime.now();
        this.details   = params;
    }

    @Override public String getId()                   { return id; }
    @Override public LocalDateTime getTimestamp()     { return timestamp; }
    @Override public String getAction()               { return action; }
    @Override public Map<String, Object> getDetails() { return details; }
    public Long getSaleId()                           { return saleId; }
    public String getMethod()                         { return method; }
    public Double getAmount()                         { return amount; }
    public void setId(String id)                      { this.id = id; }
    public void setSaleId(Long saleId)                { this.saleId = saleId; }
    public void setAction(String action)              { this.action = action; }
    public void setMethod(String method)              { this.method = method; }
    public void setAmount(Double amount)              { this.amount = amount; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public void setDetails(Map<String, Object> details){ this.details = details; }
}
