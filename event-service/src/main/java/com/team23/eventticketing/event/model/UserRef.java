package com.team23.eventticketing.event.model;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class UserRef {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String role;

    public Long getId() { return id; }
    public String getRole() { return role; }
}