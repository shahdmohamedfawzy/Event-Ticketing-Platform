package com.team23.eventticketing.ticket.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    List<Ticket> findByTicketCodeIn(List<String> ticketCodes);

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
    @Query(value = "SELECT COUNT(*) FROM tickets WHERE status IN ('EXPIRED', 'CANCELLED') AND issued_at < :cutoff", nativeQuery = true)
    long countExpiredOrCancelledBefore(@Param("cutoff") LocalDateTime cutoff);

    @Modifying
    @Query(value = "DELETE FROM tickets WHERE status IN ('EXPIRED', 'CANCELLED') AND issued_at < :cutoff", nativeQuery = true)
    void deleteExpiredOrCancelledBefore(@Param("cutoff") LocalDateTime cutoff);
    // S4-F9: Find Unused Tickets for Upcoming Events
    @Query(value = "SELECT t.id, t.attendee_name, t.ticket_code, b.id, e.name, e.event_date " +
           "FROM tickets t " +
           "JOIN bookings b ON t.booking_id = b.id " +
           "JOIN events e ON b.event_id = e.id " +
           "WHERE t.status = 'VALID' AND e.status = 'UPCOMING'", nativeQuery = true)
    Object[] findUnusedTicketsForUpcomingEvents();
    // S4-F8: Event Attendance Summary
    @Query(value = "SELECT COUNT(*) as total, " +
           "SUM(CASE WHEN t.status = 'USED' THEN 1 ELSE 0 END) as used, " +
           "SUM(CASE WHEN t.status = 'VALID' THEN 1 ELSE 0 END) as valid, " +
           "MAX(t.issued_at) as last_checkin " +
           "FROM tickets t " +
           "JOIN bookings b ON t.booking_id = b.id " +
           "WHERE b.event_id = :eventId " +
           "GROUP BY b.event_id", nativeQuery = true)
    List<Object[]> getEventAttendanceSummary(@Param("eventId") Long eventId);
    // S4-F5: Filter Tickets by Metadata (JSONB Query)
    @Query(value = "SELECT * FROM tickets WHERE metadata ->> :key = :value", nativeQuery = true)
    List<Ticket> findByMetadataKeyEqualsValue(@Param("key") String key, @Param("value") String value);

    @Query(value = "SELECT * FROM tickets WHERE CAST(metadata ->> :key AS NUMERIC) > CAST(:value AS NUMERIC)", nativeQuery = true)
    List<Ticket> findByMetadataKeyGreaterThan(@Param("key") String key, @Param("value") String value);

    @Query(value = "SELECT * FROM tickets WHERE CAST(metadata ->> :key AS NUMERIC) < CAST(:value AS NUMERIC)", nativeQuery = true)
    List<Ticket> findByMetadataKeyLessThan(@Param("key") String key, @Param("value") String value);

    boolean existsByTicketCode(String ticketCode);

    @Query(value = "SELECT status, COUNT(*) FROM tickets WHERE issued_at BETWEEN :start AND :end GROUP BY status", nativeQuery = true)
    List<Object[]> countByStatusInRange(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    long countByBookingIdAndStatus(Long bookingId, TicketStatus status);

    long countByEventId(Long eventId);

    long countByEventIdAndStatus(Long eventId, TicketStatus status);
}
