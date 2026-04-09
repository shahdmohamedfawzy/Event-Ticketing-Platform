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

    @Query(value = """
            SELECT
                t.id                                                          AS ticketId,
                t.attendee_name                                               AS attendeeName,
                t.booking_id                                                  AS bookingId,
                e.name                                                        AS eventName,
                CAST(e.details->>'venueLat' AS DOUBLE PRECISION)             AS eventLat,
                CAST(e.details->>'venueLon' AS DOUBLE PRECISION)             AS eventLon,
                SQRT(
                    POWER(CAST(e.details->>'venueLat' AS DOUBLE PRECISION) - :lat, 2) +
                    POWER(CAST(e.details->>'venueLon' AS DOUBLE PRECISION) - :lon, 2)
                ) * 111                                                       AS distanceKm
            FROM tickets t
            JOIN bookings b ON t.booking_id = b.id
            JOIN events e   ON b.event_id   = e.id
            WHERE t.status = 'VALID'
              AND e.details->>'venueLat' IS NOT NULL
              AND e.details->>'venueLon' IS NOT NULL
              AND SQRT(
                    POWER(CAST(e.details->>'venueLat' AS DOUBLE PRECISION) - :lat, 2) +
                    POWER(CAST(e.details->>'venueLon' AS DOUBLE PRECISION) - :lon, 2)
                  ) * 111 <= :radiusKm
            ORDER BY distanceKm ASC
            """, nativeQuery = true)
    List<Object[]> findNearbyTickets(@Param("lat") Double lat,
                                     @Param("lon") Double lon,
                                     @Param("radiusKm") Double radiusKm);
}
