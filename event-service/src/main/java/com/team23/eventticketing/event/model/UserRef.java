package com.team23.eventticketing.event.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
public class UserRef {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", insertable = false, updatable = false)
    private String name;

    @Column(name = "email", insertable = false, updatable = false)
    private String email;

    @Column(name = "password", insertable = false, updatable = false)
    private String password;

    @Column(name = "phone", insertable = false, updatable = false)
    private String phone;

    @Column(name = "role", insertable = false, updatable = false)
    private String role;

    @Column(name = "status", insertable = false, updatable = false)
    private String status;

    @Column(name = "created_at",
            columnDefinition = "TIMESTAMP DEFAULT NOW()",
            insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public String getRole() { return role; }
}