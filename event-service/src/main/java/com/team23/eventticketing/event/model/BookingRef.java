package com.team23.eventticketing.event.model;

import jakarta.persistence.*;

@Entity
@Table(name = "bookings")
public class BookingRef {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "status")
    private String status;

    public Long getId() { return id; }
    public Long getEventId() { return eventId; }
    public String getStatus() { return status; }
}