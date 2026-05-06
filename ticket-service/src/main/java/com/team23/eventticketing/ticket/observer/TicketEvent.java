package com.team23.eventticketing.ticket.observer;

import com.team23.eventticketing.observer.MongoEvent;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;
import java.util.Map;

@Document(collection = "ticket_events")
public class TicketEvent implements MongoEvent {
    @Id private String id;
    private Long ticketId;
    private String eventType;
    private String action;
    private LocalDateTime timestamp;
    private Map<String, Object> details;

    public TicketEvent() {
    }

    public TicketEvent(Map<String, Object> params) {
        this.ticketId  = params.get("ticketId") != null ? Long.valueOf(params.get("ticketId").toString()) : null;
        this.eventType = (String) params.get("eventType");
        this.action    = (String) params.get("action");
        if (this.eventType == null) {
            this.eventType = this.action;
        }
        this.timestamp = LocalDateTime.now();
        this.details   = params;
    }

    @Override public String getId()                   { return id; }
    @Override public LocalDateTime getTimestamp()     { return timestamp; }
    @Override public String getAction()               { return action; }
    @Override public Map<String, Object> getDetails() { return details; }
    public Long getTicketId()                         { return ticketId; }
    public String getEventType()                      { return eventType; }
}
