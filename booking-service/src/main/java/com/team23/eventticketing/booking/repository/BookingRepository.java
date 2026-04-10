package com.team23.eventticketing.booking.repository;

import com.team23.eventticketing.booking.model.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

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
}
