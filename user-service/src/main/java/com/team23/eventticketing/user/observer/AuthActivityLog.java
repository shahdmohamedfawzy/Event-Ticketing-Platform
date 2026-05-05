package com.team23.eventticketing.user.observer;
import com.team23.eventticketing.observer.MongoEvent;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;
import java.util.Map;
@Document(collection = "auth_activity_log")
public class AuthActivityLog implements MongoEvent {
    @Id
    private String id;
    private LocalDateTime timestamp;
    private String action;
    private Map<String, Object> details;
    public AuthActivityLog() {}
    public AuthActivityLog(String action, Map<String, Object> details) {
        this.timestamp = LocalDateTime.now();
        this.action = action;
        this.details = details;
    }
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public Map<String, Object> getDetails() { return details; }
    public void setDetails(Map<String, Object> details) { this.details = details; }
}
