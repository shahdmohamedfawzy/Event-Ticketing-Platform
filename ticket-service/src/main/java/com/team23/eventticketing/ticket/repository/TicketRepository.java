package com.team23.eventticketing.ticket.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.team23.eventticketing.ticket.model.Ticket;
import com.team23.eventticketing.ticket.model.TicketStatus;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    @Query(value = "SELECT 1 FROM bookings WHERE id = :bookingId", nativeQuery = true)
    Integer existsBookingById(@Param("bookingId") Long bookingId);

    List<Ticket> findByIssuedAtBetweenOrderByIssuedAtAsc(LocalDateTime startDate, LocalDateTime endDate);

    List<Ticket> findByIssuedAtBetweenAndStatusOrderByIssuedAtAsc(LocalDateTime startDate, LocalDateTime endDate, TicketStatus status);

    Optional<Ticket> findFirstByBookingIdOrderByIssuedAtDesc(Long bookingId);

    // S4-F9: Find Unused Tickets for Upcoming Events
    @Query(value = "SELECT t.id, t.attendee_name, t.ticket_code, b.id, e.name, e.event_date " +
           "FROM tickets t " +
           "JOIN bookings b ON t.booking_id = b.id " +
           "JOIN events e ON b.event_id = e.id " +
           "WHERE t.status = 'VALID' AND e.status = 'UPCOMING'", nativeQuery = true)
    Object[] findUnusedTicketsForUpcomingEvents();
}
