package com.team23.eventticketing.event.model;

import java.time.LocalDateTime;
import java.util.Map;

public interface MongoDBEvent {
    String getId();
    LocalDateTime getTimestamp();
    String getAction();
    Map<String, Object> getDetails();
}