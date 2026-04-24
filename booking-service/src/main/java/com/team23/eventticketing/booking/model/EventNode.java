package com.team23.eventticketing.booking.model;

import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;

@Node("Event")
public class EventNode {

    @Id
    private Long eventId;

    private String name;

    private String category;

    public EventNode() {
    }

    public EventNode(Long eventId, String name, String category) {
        this.eventId = eventId;
        this.name = name;
        this.category = category;
    }

    public Long getEventId() {
        return eventId;
    }

    public EventNode setEventId(Long eventId) {
        this.eventId = eventId;
        return this;
    }

    public String getName() {
        return name;
    }

    public EventNode setName(String name) {
        this.name = name;
        return this;
    }

    public String getCategory() {
        return category;
    }

    public EventNode setCategory(String category) {
        this.category = category;
        return this;
    }
}