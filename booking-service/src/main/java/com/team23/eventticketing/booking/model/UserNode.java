package com.team23.eventticketing.booking.model;

import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;

@Node("User")
public class UserNode {

    @Id
    private Long userId;

    private String name;

    public UserNode() {
    }

    public UserNode(Long userId, String name) {
        this.userId = userId;
        this.name = name;
    }

    public Long getUserId() {
        return userId;
    }

    public UserNode setUserId(Long userId) {
        this.userId = userId;
        return this;
    }

    public String getName() {
        return name;
    }

    public UserNode setName(String name) {
        this.name = name;
        return this;
    }
}