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

    List<Ticket> findByIssuedAtBetweenOrderByIssuedAtAsc(LocalDateTime startDate, LocalDateTime endDate);

    List<Ticket> findByIssuedAtBetweenAndStatusOrderByIssuedAtAsc(LocalDateTime startDate, LocalDateTime endDate, TicketStatus status);

    Optional<Ticket> findFirstByBookingIdOrderByIssuedAtDesc(Long bookingId);

    List<Ticket> findByTicketCodeIn(List<String> ticketCodes);

    List<Ticket> findByBookingId(Long bookingId);

    List<Ticket> findByBookingIdAndStatus(Long bookingId, TicketStatus status);

    @Query(value = "SELECT COUNT(*) FROM tickets WHERE status IN ('EXPIRED', 'CANCELLED') AND issued_at < :cutoff", nativeQuery = true)
    long countExpiredOrCancelledBefore(@Param("cutoff") LocalDateTime cutoff);

    @Modifying
    @Query(value = "DELETE FROM tickets WHERE status IN ('EXPIRED', 'CANCELLED') AND issued_at < :cutoff", nativeQuery = true)
    void deleteExpiredOrCancelledBefore(@Param("cutoff") LocalDateTime cutoff);

    // S4-F9 (local-only): VALID tickets that already carry a denormalized eventId.
    // Caller resolves event metadata via EventServiceClient (Feign) and filters UPCOMING.
    @Query("SELECT t FROM Ticket t WHERE t.status = com.team23.eventticketing.ticket.model.TicketStatus.VALID AND t.eventId IS NOT NULL")
    List<Ticket> findValidTicketsWithEventId();

    // S4-F8 (local-only): attendance summary by denormalized event_id.
    // Returns one row: [total, used, valid, lastCheckIn]
    @Query(value = "SELECT COUNT(*) AS total, " +
           "       SUM(CASE WHEN status = 'USED' THEN 1 ELSE 0 END) AS used, " +
           "       SUM(CASE WHEN status = 'VALID' THEN 1 ELSE 0 END) AS valid, " +
           "       MAX(CASE WHEN status = 'USED' THEN issued_at END) AS last_checkin " +
           "FROM tickets WHERE event_id = :eventId", nativeQuery = true)
    List<Object[]> getEventAttendanceSummaryByEventId(@Param("eventId") Long eventId);

    // S4-F5: Filter Tickets by Metadata (JSONB Query) — local-only.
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

    // booking.placed consumer uses this to backfill any pre-existing tickets without eventId.
    @Modifying
    @Query("UPDATE Ticket t SET t.eventId = :eventId WHERE t.bookingId = :bookingId AND t.eventId IS NULL")
    int backfillEventIdForBooking(@Param("bookingId") Long bookingId, @Param("eventId") Long eventId);
}
