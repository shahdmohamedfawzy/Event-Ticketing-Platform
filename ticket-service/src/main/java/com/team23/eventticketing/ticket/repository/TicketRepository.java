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
}
