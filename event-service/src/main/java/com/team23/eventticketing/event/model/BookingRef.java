package com.team23.eventticketing.event.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "bookings")
public class BookingRef {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "status")
    private String status;

    @Column(name = "contact_email")
    private String contactEmail;

    @Column(name = "total_amount")
    private Double totalAmount;

    @Column(name = "booking_date")
    private LocalDateTime bookingDate;

    public Long getId() { return id; }
    public Long getEventId() { return eventId; }
    public Long getUserId() { return userId; }
    public String getStatus() { return status; }
    public String getContactEmail() { return contactEmail; }
    public Double getTotalAmount() { return totalAmount; }
    public LocalDateTime getBookingDate() { return bookingDate; }
}