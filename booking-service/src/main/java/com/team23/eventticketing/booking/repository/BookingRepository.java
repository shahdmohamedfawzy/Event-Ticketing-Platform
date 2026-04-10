package com.team23.eventticketing.booking.repository;

import com.team23.eventticketing.booking.model.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query(value = """
    SELECT
        COUNT(*) as total,
        COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0) as completed,
        COALESCE(SUM(CASE WHEN status = 'CANCELLED' THEN 1 ELSE 0 END), 0) as cancelled,
        COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN total_amount ELSE 0 END), 0) as revenue
    FROM bookings
    WHERE booking_date BETWEEN :start AND :end
    """, nativeQuery = true)
    List<Object[]> getAnalyticsData(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);



    @Query(value = "SELECT id, status FROM events WHERE id = :eventId", nativeQuery = true)
    List<Map<String, Object>> findEventByIdNative(@Param("eventId") Long eventId);

    @Query(value = "SELECT AVG(capacity) FROM event_sessions WHERE event_id = :eventId", nativeQuery = true)
    Double findAverageSessionCapacityByEventId(@Param("eventId") Long eventId);

    @Query(value = "SELECT COUNT(*) FROM bookings WHERE event_id = :eventId AND status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN')", nativeQuery = true)
    Long countActiveBookingsByEventId(@Param("eventId") Long eventId);

    @Query(value = "SELECT * FROM bookings WHERE " +
            "(:status IS NULL OR status = :status) AND " +
            "booking_date >= :startDate AND booking_date <= :endDate " +
            "ORDER BY booking_date DESC", nativeQuery = true)
    List<Booking> searchByStatusAndDateRange(
            @Param("status") String status,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);


    @Query(value = "SELECT * FROM bookings WHERE metadata ->> :key = :value", nativeQuery = true)
    List<Booking> findByMetadataKeyValue(@Param("key") String key, @Param("value") String value);

    @Modifying
    @Transactional
    @Query(value = "UPDATE tickets SET status = 'CANCELLED' WHERE booking_id = :bookingId AND status = 'VALID'", nativeQuery = true)
    void cancelValidTickets(@Param("bookingId") Long bookingId);

    @Modifying
    @Transactional
    @Query(value = "INSERT INTO ticket_sales (booking_id, user_id, amount, method, status, transaction_details, created_at) " +
            "VALUES (:bookingId, :userId, :amount, 'CREDIT_CARD', 'PENDING', '{}'::jsonb, NOW())", nativeQuery = true)
    void createPendingTicketSale(@Param("bookingId") Long bookingId, @Param("userId") Long userId, @Param("amount") Double amount);
}
