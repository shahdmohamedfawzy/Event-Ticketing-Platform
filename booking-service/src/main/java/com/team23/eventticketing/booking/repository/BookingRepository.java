package com.team23.eventticketing.booking.repository;

import com.team23.eventticketing.booking.model.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;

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

}
