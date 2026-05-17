package com.team23.eventticketing.booking.repository;

import com.team23.eventticketing.booking.model.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.Optional;
import com.team23.eventticketing.booking.model.BookingStatus;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query(value = """
    SELECT
        COUNT(*) as total,
        COALESCE(SUM(CASE WHEN status::text = 'COMPLETED' THEN 1 ELSE 0 END), 0) as completed,
        COALESCE(SUM(CASE WHEN status::text = 'CANCELLED' THEN 1 ELSE 0 END), 0) as cancelled,
        COALESCE(SUM(CASE WHEN status::text = 'COMPLETED' THEN total_amount ELSE 0 END), 0) as revenue
    FROM bookings
    WHERE booking_date BETWEEN :start AND :end
    """, nativeQuery = true)
    List<Object[]> getAnalyticsData(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);



    @Query(value = "SELECT id, status FROM events WHERE id = :eventId", nativeQuery = true)
    List<Map<String, Object>> findEventByIdNative(@Param("eventId") Long eventId);

    @Query(value = "SELECT id, name, category FROM events WHERE id = :eventId", nativeQuery = true)
    List<Map<String, Object>> findEventForGraphById(@Param("eventId") Long eventId);

    @Query(value = "SELECT id, name FROM users WHERE id = :userId", nativeQuery = true)
    List<Map<String, Object>> findUserByIdNative(@Param("userId") Long userId);

    @Query(value = "SELECT AVG(capacity) FROM event_sessions WHERE event_id = :eventId", nativeQuery = true)
    Double findAverageSessionCapacityByEventId(@Param("eventId") Long eventId);

    @Query(value = "SELECT COUNT(*) FROM bookings WHERE event_id = :eventId AND status::text IN ('PENDING', 'CONFIRMED', 'CHECKED_IN')", nativeQuery = true)
    Long countActiveBookingsByEventId(@Param("eventId") Long eventId);

    @Query(value = "SELECT * FROM bookings WHERE " +
            "(:status IS NULL OR status::text = :status) AND " +
            "booking_date >= :startDate AND booking_date <= :endDate " +
            "ORDER BY booking_date DESC", nativeQuery = true)
    List<Booking> searchByStatusAndDateRange(
            @Param("status") String status,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);


    @Query(value = "SELECT * FROM bookings WHERE metadata ->> :key = :value", nativeQuery = true)
    List<Booking> findByMetadataKeyValue(@Param("key") String key, @Param("value") String value);

    @Query(value = "SELECT COUNT(*) FROM users WHERE id = :userId", nativeQuery = true)
    Integer countUserById(@Param("userId") Long userId);

    @Query(value = """
    SELECT id, name, category::text, event_date
    FROM events
    WHERE id IN (:eventIds)
    """, nativeQuery = true)
    List<Object[]> findRecommendationEventDetails(@Param("eventIds") List<Long> eventIds);

    @Modifying
    @Transactional
    @Query(value = "UPDATE tickets SET status = 'CANCELLED' WHERE booking_id = :bookingId AND status = 'VALID'", nativeQuery = true)
    void cancelValidTickets(@Param("bookingId") Long bookingId);

    @Modifying
    @Transactional
    @Query(value = "INSERT INTO ticket_sales (booking_id, user_id, amount, method, status, created_at) " +
            "VALUES (:bookingId, :userId, :amount, 'CREDIT_CARD', 'PENDING', NOW())", nativeQuery = true)
    void createPendingTicketSale(@Param("bookingId") Long bookingId, @Param("userId") Long userId, @Param("amount") Double amount);
    @Query(value = """
    SELECT
        COUNT(*) as total_bookings,
        COALESCE(SUM(CASE WHEN status::text = 'COMPLETED' THEN total_amount ELSE 0 END), 0) as total_revenue,
        COALESCE(SUM(CASE WHEN status::text = 'COMPLETED' THEN 1 ELSE 0 END), 0) as completed_count,
        COALESCE(SUM(CASE WHEN status::text = 'CONFIRMED' THEN 1 ELSE 0 END), 0) as confirmed_count,
        COALESCE(SUM(CASE WHEN status::text = 'CHECKED_IN' THEN 1 ELSE 0 END), 0) as checked_in_count,
        COALESCE(SUM(CASE WHEN status::text = 'CANCELLED' THEN 1 ELSE 0 END), 0) as cancelled_count,
        COALESCE(SUM(CASE WHEN status::text = 'PENDING' THEN 1 ELSE 0 END), 0) as pending_count
    FROM bookings
    WHERE booking_date BETWEEN :start AND :end
    """, nativeQuery = true)
    List<Object[]> getDashboardData(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);


    @Query(value = """
    SELECT COUNT(*)
    FROM bookings
    WHERE user_id = :userId
""", nativeQuery = true)
    Long countByUserIdInternal(@Param("userId") Long userId);

    Long countByUserIdAndStatus(Long userId, BookingStatus status);

    @Query(value = """
    SELECT COUNT(*)
    FROM bookings
    WHERE user_id = :userId
      AND status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN', 'COMPLETING', 'PAYMENT_PENDING')
""", nativeQuery = true)
    Integer countActiveBookingsByUserIdInternal(@Param("userId") Long userId);

    @Query(value = """
    SELECT COALESCE(SUM(total_amount), 0)
    FROM bookings
    WHERE user_id = :userId
      AND status = 'COMPLETED'
""", nativeQuery = true)
    Double sumCompletedAmountByUserIdInternal(@Param("userId") Long userId);

    @Query(value = """
    SELECT COALESCE(AVG(total_amount), 0)
    FROM bookings
    WHERE user_id = :userId
      AND status = 'COMPLETED'
""", nativeQuery = true)
    Double avgCompletedAmountByUserIdInternal(@Param("userId") Long userId);

    @Query(value = """
    SELECT COALESCE(SUM(total_amount), 0)
    FROM bookings
    WHERE user_id = :userId
      AND status = 'COMPLETED'
      AND booking_date BETWEEN :startDate AND :endDate
""", nativeQuery = true)
    Double sumCompletedAmountByUserIdAndDateRangeInternal(
            @Param("userId") Long userId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );
}
