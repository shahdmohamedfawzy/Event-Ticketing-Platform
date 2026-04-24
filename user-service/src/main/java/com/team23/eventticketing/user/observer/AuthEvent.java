package com.team23.eventticketing.user.observer;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.Map;

@Document(collection = "auth_events")
public class AuthEvent implements MongoEvent {

    @Id
    private String id;
    private Long userId;
    private String action;
    private LocalDateTime timestamp;
    private Map<String, Object> details;

    public AuthEvent(Map<String, Object> params) {
        this.userId    = params.get("userId") != null ? Long.valueOf(params.get("userId").toString()) : null;
        this.action    = (String) params.get("action");
        this.timestamp = LocalDateTime.now();
        this.details   = params;
    }

    @Override public String getId()                  { return id; }
    @Override public LocalDateTime getTimestamp()    { return timestamp; }
    @Override public String getAction()              { return action; }
    @Override public Map<String, Object> getDetails(){ return details; }
    public Long getUserId()                          { return userId; }
}
